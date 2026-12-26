package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

/**
 * One disk worker for texture-pack import, replace, and remove.
 * Copies land in a staging folder and replace the live pack only after the
 * copy finishes, so a failed job leaves the previous pack in place.
 */
final class TextureQueue {
    static final String STAGING = ".textures-staging";
    static final String OLD = ".textures-old";
    static final String REMOVING = ".textures-removing";

    enum Kind { IMPORT, REPLACE, REMOVE }

    enum Stage { QUEUED, COUNTING, COPYING, REMOVING, INSTALLING, CHECKING, DONE, FAILED }

    interface Listener {
        void onTextureQueue(Snapshot snapshot);
    }

    static final class Job {
        final String id;
        final String gameId;
        final String displayName;
        final Kind kind;
        final File pack;
        final File dest;
        final File source;
        Stage stage;
        int filesDone;
        int filesTotal;
        String error;
        boolean unread;

        Job(String id, String gameId, String displayName, Kind kind, File pack, File dest, File source) {
            this.id = id;
            this.gameId = gameId;
            this.displayName = displayName;
            this.kind = kind;
            this.pack = pack;
            this.dest = dest;
            this.source = source;
            this.stage = Stage.QUEUED;
            this.error = "";
        }

        Job copy() {
            Job copy = new Job(id, gameId, displayName, kind, pack, dest, source);
            copy.stage = stage;
            copy.filesDone = filesDone;
            copy.filesTotal = filesTotal;
            copy.error = error;
            copy.unread = unread;
            return copy;
        }

        boolean active() {
            return stage != Stage.DONE && stage != Stage.FAILED;
        }
    }

    static final class Snapshot {
        final List<Job> jobs;
        final Job current;
        final boolean busy;

        Snapshot(List<Job> jobs, Job current) {
            this.jobs = Collections.unmodifiableList(jobs);
            this.current = current;
            this.busy = current != null || !jobs.isEmpty();
        }

        Job forGame(String gameId) {
            if (gameId == null) return null;
            if (current != null && gameId.equals(current.gameId)) return current;
            for (Job job : jobs) {
                if (gameId.equals(job.gameId)) return job;
            }
            return null;
        }
    }

    private static final TextureQueue SHARED = new TextureQueue();

    private final Object lock = new Object();
    private final List<Job> waiting = new ArrayList<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private Job current;
    private Job lastFinished;
    private Thread worker;
    private int nextId = 1;
    private long lastNotifyMs;
    private CountDownLatch testGate;

    TextureQueue() {}

    static TextureQueue shared() {
        return SHARED;
    }

    void addListener(Listener listener) {
        if (listener != null) listeners.add(listener);
    }

    void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    Snapshot snapshot() {
        synchronized (lock) {
            return snapshotLocked();
        }
    }

    boolean busy() {
        synchronized (lock) {
            return current != null || !waiting.isEmpty();
        }
    }

    boolean busyFor(String gameId) {
        synchronized (lock) {
            return snapshotLocked().forGame(gameId) != null;
        }
    }

    /** Live folder chosen the same way the engine looks for a pack. */
    static File destination(File pack) {
        return ContentFiles.texturesDir(pack);
    }

    String enqueue(File pack, String displayName, Kind kind, File source) throws IOException {
        if (pack == null || !pack.isDirectory()) throw new IOException("the game folder is unavailable");
        if (kind == null) throw new IOException("texture job is missing");
        if (kind != Kind.REMOVE) {
            if (source == null || !source.isDirectory()) {
                throw new IOException("choose a texture pack folder");
            }
            if (overlaps(source, pack)) {
                throw new IOException("choose a folder outside this game's pack");
            }
        }
        File dest = destination(pack);
        Job job;
        synchronized (lock) {
            if (snapshotLocked().forGame(pack.getName()) != null) {
                throw new IOException("this game already has a texture job");
            }
            if (kind == Kind.REMOVE && !ContentFiles.texturePackPresent(pack)) {
                throw new IOException("this game has no texture pack");
            }
            job = new Job("texture-" + nextId++, pack.getName(),
                    displayName == null || displayName.trim().isEmpty() ? pack.getName() : displayName,
                    kind, pack, dest, source);
            waiting.add(job);
            startWorkerLocked();
        }
        notifyListeners(true);
        return job.id;
    }

    boolean dropWaiting(String jobId) {
        if (jobId == null) return false;
        boolean dropped = false;
        synchronized (lock) {
            for (int i = 0; i < waiting.size(); i++) {
                if (jobId.equals(waiting.get(i).id)) {
                    waiting.remove(i);
                    dropped = true;
                    break;
                }
            }
        }
        if (dropped) notifyListeners(true);
        return dropped;
    }

    /** Clears leftover staging and finishes an interrupted swap or remove. */
    static void recover(File pack) {
        if (pack == null || !pack.isDirectory()) return;
        recoverParent(pack, new File(pack, "textures"));
        recoverParent(new File(pack, "data"), new File(new File(pack, "data"), "textures"));
    }

    static String progressLine(Job job) {
        if (job == null) return "";
        String counts = job.filesTotal > 0
                ? " · " + job.filesDone + " of " + job.filesTotal
                : "";
        switch (job.stage) {
            case QUEUED:
                return "Texture job queued";
            case COUNTING:
                return "Counting texture files" + counts;
            case COPYING:
                return "Copying textures" + counts;
            case REMOVING:
                return "Removing textures" + counts;
            case INSTALLING:
                return "Installing texture pack";
            case CHECKING:
                return "Checking texture pack";
            case DONE:
                return job.kind == Kind.REMOVE ? "Texture pack removed" : "Texture pack installed";
            case FAILED:
                return job.error.isEmpty() ? "Texture job failed" : job.error;
            default:
                return "Texture job";
        }
    }

    void holdWorkerForTest(CountDownLatch gate) {
        testGate = gate;
    }

    void awaitIdle(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + Math.max(0L, timeoutMs);
        synchronized (lock) {
            while (current != null || !waiting.isEmpty()) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0L) throw new InterruptedException("texture queue still busy");
                lock.wait(left);
            }
        }
    }

    private Snapshot snapshotLocked() {
        List<Job> jobs = new ArrayList<>();
        Job running = current == null ? null : current.copy();
        if (running != null) jobs.add(running);
        for (Job job : waiting) jobs.add(job.copy());
        return new Snapshot(jobs, running);
    }

    private void startWorkerLocked() {
        if (worker != null && worker.isAlive()) return;
        worker = new Thread(this::runWorker, "ApricotTextures");
        worker.setDaemon(true);
        worker.start();
    }

    private void runWorker() {
        while (true) {
            Job job;
            synchronized (lock) {
                if (waiting.isEmpty()) {
                    current = null;
                    worker = null;
                    lock.notifyAll();
                    job = null;
                } else {
                    job = waiting.remove(0);
                    current = job;
                }
            }
            if (job == null) {
                notifyListeners(true);
                return;
            }
            notifyListeners(true);
            try {
                CountDownLatch gate = testGate;
                if (gate != null) gate.await();
                runJob(job);
                job.stage = Stage.DONE;
                job.error = "";
            } catch (IOException | RuntimeException | InterruptedException error) {
                if (error instanceof InterruptedException) Thread.currentThread().interrupt();
                job.stage = Stage.FAILED;
                job.error = error.getMessage() == null ? "texture job failed" : error.getMessage();
                cleanupFailed(job);
            }
            synchronized (lock) {
                lastFinished = job.copy();
                current = null;
                lock.notifyAll();
            }
            notifyListeners(true);
        }
    }

    private void runJob(Job job) throws IOException {
        recover(job.pack);
        if (job.kind == Kind.REMOVE) {
            removePack(job);
        } else {
            installPack(job);
        }
        setStage(job, Stage.CHECKING);
        File live = destination(job.pack);
        job.unread = ContentFiles.texturePackPresent(job.pack)
                && ContentFiles.hasUnreadTextures(live);
        publish(job, true);
    }

    private void installPack(Job job) throws IOException {
        File parent = job.dest.getParentFile();
        if (parent == null) throw new IOException("texture folder has no parent");
        if (!parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create " + parent.getName());
        }
        File staging = new File(parent, STAGING);
        deleteTree(staging, null);
        setStage(job, Stage.COUNTING);
        Count count = countTree(job.source);
        job.filesTotal = count.files;
        job.filesDone = 0;
        publish(job, true);
        long free = parent.getUsableSpace();
        if (free > 0L && count.bytes > free) {
            throw new IOException("not enough free space for this texture pack");
        }
        setStage(job, Stage.COPYING);
        copyTree(job.source, staging, job);
        setStage(job, Stage.INSTALLING);
        File old = new File(parent, OLD);
        deleteTree(old, null);
        if (job.dest.exists()) {
            if (!job.dest.renameTo(old)) {
                throw new IOException("could not move the current texture pack aside");
            }
        }
        if (!staging.renameTo(job.dest)) {
            if (old.exists() && !job.dest.exists()) old.renameTo(job.dest);
            throw new IOException("could not install the new texture pack");
        }
        deleteTree(old, null);
    }

    private void removePack(Job job) throws IOException {
        File parent = job.dest.getParentFile();
        if (parent == null) throw new IOException("texture folder has no parent");
        File removing = new File(parent, REMOVING);
        deleteTree(removing, null);
        if (!job.dest.exists()) return;
        setStage(job, Stage.COUNTING);
        Count count = countTree(job.dest);
        job.filesTotal = count.files;
        job.filesDone = 0;
        publish(job, true);
        if (!job.dest.renameTo(removing)) {
            throw new IOException("could not move the texture pack aside");
        }
        setStage(job, Stage.REMOVING);
        deleteTree(removing, job);
    }

    private void cleanupFailed(Job job) {
        File parent = job.dest == null ? null : job.dest.getParentFile();
        if (parent == null) return;
        deleteTree(new File(parent, STAGING), null);
        File old = new File(parent, OLD);
        if (old.exists() && !job.dest.exists()) old.renameTo(job.dest);
    }

    private void setStage(Job job, Stage stage) {
        job.stage = stage;
        publish(job, true);
    }

    private void publish(Job job, boolean force) {
        notifyListeners(force);
    }

    private void notifyListeners(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastNotifyMs < 200L) return;
        lastNotifyMs = now;
        Snapshot snapshot = snapshot();
        for (Listener listener : listeners) listener.onTextureQueue(snapshot);
    }

    private void copyTree(File from, File to, Job job) throws IOException {
        if (Files.isSymbolicLink(from.toPath())) {
            throw new IOException("texture pack contains a symbolic link");
        }
        if (from.isDirectory()) {
            if (!to.isDirectory() && !to.mkdirs()) {
                throw new IOException("could not create " + to.getName());
            }
            File[] children = from.listFiles();
            if (children == null) throw new IOException("could not read " + from.getName());
            for (File child : children) copyTree(child, new File(to, child.getName()), job);
            return;
        }
        if (!from.isFile()) throw new IOException("texture pack contains an unsupported file");
        File parent = to.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create " + parent.getName());
        }
        try (FileInputStream input = new FileInputStream(from);
                FileOutputStream output = new FileOutputStream(to)) {
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = input.read(buffer)) > 0) output.write(buffer, 0, read);
        }
        job.filesDone++;
        publish(job, false);
    }

    private void deleteTree(File file, Job job) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteTree(child, job);
            }
        }
        boolean counted = job != null && file.isFile();
        file.delete();
        if (counted) {
            job.filesDone++;
            publish(job, false);
        }
    }

    private static Count countTree(File file) throws IOException {
        if (file == null || !file.exists()) return new Count(0, 0L);
        if (Files.isSymbolicLink(file.toPath())) {
            throw new IOException("texture pack contains a symbolic link");
        }
        if (file.isFile()) return new Count(1, Math.max(0L, file.length()));
        if (!file.isDirectory()) throw new IOException("texture pack contains an unsupported file");
        File[] children = file.listFiles();
        if (children == null) throw new IOException("could not read " + file.getName());
        int files = 0;
        long bytes = 0L;
        for (File child : children) {
            Count nested = countTree(child);
            files += nested.files;
            bytes += nested.bytes;
        }
        return new Count(files, bytes);
    }

    private static void recoverParent(File parent, File live) {
        if (parent == null || !parent.isDirectory()) return;
        deleteQuiet(new File(parent, STAGING));
        File removing = new File(parent, REMOVING);
        if (removing.exists()) deleteQuiet(removing);
        File old = new File(parent, OLD);
        if (!old.exists()) return;
        if (!live.exists()) {
            old.renameTo(live);
        } else {
            deleteQuiet(old);
        }
    }

    private static void deleteQuiet(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteQuiet(child);
            }
        }
        file.delete();
    }

    private static boolean overlaps(File source, File pack) throws IOException {
        String from = source.getCanonicalPath();
        String to = pack.getCanonicalPath();
        return from.equals(to) || from.startsWith(to + File.separator) || to.startsWith(from + File.separator);
    }

    private static final class Count {
        final int files;
        final long bytes;

        Count(int files, long bytes) {
            this.files = files;
            this.bytes = bytes;
        }
    }

    Job lastFinished() {
        synchronized (lock) {
            return lastFinished == null ? null : lastFinished.copy();
        }
    }

    static String kindLabel(Kind kind) {
        if (kind == Kind.REMOVE) return "Remove texture pack";
        if (kind == Kind.REPLACE) return "Replace texture pack";
        return "Import texture pack";
    }

    static String summary(Job job) {
        if (job == null) return "";
        return kindLabel(job.kind) + " · " + job.displayName + " · " + progressLine(job);
    }
}
