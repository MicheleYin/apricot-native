package com.micheleyin.apricotnative;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

/**
 * Keeps texture-pack jobs running while the launcher is in the background,
 * and shows their progress in a notification.
 */
public final class TextureService extends Service implements TextureQueue.Listener {
    static final String ACTION_WATCH = "com.micheleyin.apricotnative.TextureService.WATCH";
    private static final String CHANNEL = "textures";
    private static final int SHOWN = 2;

    private Notification.Builder shown;

    @Override
    public void onCreate() {
        super.onCreate();
        TextureQueue.shared().addListener(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        TextureQueue.Snapshot snapshot = TextureQueue.shared().snapshot();
        TextureQueue.Job job = snapshot.current != null ? snapshot.current
                : snapshot.jobs.isEmpty() ? null : snapshot.jobs.get(0);
        startForeground(SHOWN, notification(job).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        attachTap(job);
        if (!snapshot.busy) stopWhenIdle();
        return START_NOT_STICKY;
    }

    @Override
    public void onTextureQueue(TextureQueue.Snapshot snapshot) {
        TextureQueue.Job job = snapshot.current != null ? snapshot.current
                : snapshot.jobs.isEmpty() ? null : snapshot.jobs.get(0);
        if (!snapshot.busy) {
            stopWhenIdle();
            return;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        shown = notification(job);
        attachTap(job);
        manager.notify(SHOWN, shown.build());
    }

    @Override
    public void onDestroy() {
        TextureQueue.shared().removeListener(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Notification.Builder notification(TextureQueue.Job job) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Texture packs",
                NotificationManager.IMPORTANCE_LOW));
        String title = job == null ? "Texture packs" : TextureQueue.kindLabel(job.kind);
        String text = job == null ? "Finishing texture work" : TextureQueue.progressLine(job);
        if (job != null) text = job.displayName + " · " + text;
        shown = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setOnlyAlertOnce(true);
        if (job != null && job.filesTotal > 0) {
            shown.setProgress(job.filesTotal, Math.min(job.filesDone, job.filesTotal), false);
        }
        return shown;
    }

    private void attachTap(TextureQueue.Job job) {
        if (shown == null) return;
        Intent open = new Intent().setClassName(getPackageName(),
                "com.micheleyin.apricotnative.Launcher");
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra(Launcher.EXTRA_OPEN_TEXTURES, true);
        if (job != null) open.putExtra(Launcher.EXTRA_TEXTURE_GAME, job.gameId);
        shown.setContentIntent(PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        getSystemService(NotificationManager.class).notify(SHOWN, shown.build());
    }

    private void stopWhenIdle() {
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
}
