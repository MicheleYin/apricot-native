package com.micheleyin.apricotnative;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.util.Log;
import android.widget.Toast;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.atomic.AtomicIntegerArray;

/** Android capture adapters used only while a guest camera or microphone is active. */
final class HostCapture {
    static final int REQUEST_CAMERA = 0xAC01;
    static final int REQUEST_MICROPHONE = 0xAC02;

    private final Activity activity;
    private final HandlerThread cameraThread = new HandlerThread("ApricotCamera");
    private final Handler cameraHandler;
    private final AtomicIntegerArray cameraRequested = new AtomicIntegerArray(2);
    private final CameraDevice[] cameras = new CameraDevice[2];
    private final CameraCaptureSession[] sessions = new CameraCaptureSession[2];
    private final ImageReader[] imageReaders = new ImageReader[2];
    private boolean cameraPermissionPending;
    private volatile boolean microphoneRequested;
    private boolean microphonePermissionPending;
    private volatile boolean paused;
    private AudioRecord audioRecord;
    private Thread microphoneThread;
    private volatile boolean microphoneRunning;

    HostCapture(Activity activity) {
        this.activity = activity;
        cameraThread.start();
        cameraHandler = new Handler(cameraThread.getLooper());
    }

    void setCameraCapture(int port, boolean on) {
        if (port < 0 || port >= cameraRequested.length()) return;
        cameraRequested.set(port, on ? 1 : 0);
        if (!on) {
            cameraHandler.post(() -> stopCamera(port));
        } else if (!paused) {
            onUi(() -> {
                if (hasPermission(Manifest.permission.CAMERA)) {
                    startCamera(port);
                } else if (!cameraPermissionPending) {
                    cameraPermissionPending = true;
                    activity.requestPermissions(new String[] {Manifest.permission.CAMERA}, REQUEST_CAMERA);
                }
            });
        }
    }

    void setMicrophoneCapture(boolean on) {
        microphoneRequested = on;
        if (!on) {
            stopMicrophone();
        } else if (!paused) {
            onUi(() -> {
                if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                    startMicrophone();
                } else if (!microphonePermissionPending) {
                    microphonePermissionPending = true;
                    activity.requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, REQUEST_MICROPHONE);
                }
            });
        }
    }

    void permissionResult(int requestCode, boolean granted) {
        if (requestCode == REQUEST_CAMERA) {
            cameraPermissionPending = false;
            if (granted && !paused) {
                for (int port = 0; port < cameraRequested.length(); port++) {
                    if (cameraRequested.get(port) != 0) startCamera(port);
                }
            } else if (!granted) {
                for (int port = 0; port < cameraRequested.length(); port++) {
                    if (cameraRequested.get(port) != 0) Game.nativeCameraUnavailable(port);
                }
                explain(Manifest.permission.CAMERA);
            }
        } else if (requestCode == REQUEST_MICROPHONE) {
            microphonePermissionPending = false;
            if (granted && microphoneRequested && !paused) {
                startMicrophone();
            } else if (!granted) {
                explain(Manifest.permission.RECORD_AUDIO);
            }
        }
    }

    void pause() {
        paused = true;
        for (int port = 0; port < cameras.length; port++) {
            int index = port;
            cameraHandler.post(() -> stopCamera(index));
        }
        stopMicrophone();
    }

    void resume() {
        paused = false;
        if (microphoneRequested) setMicrophoneCapture(true);
        for (int port = 0; port < cameraRequested.length(); port++) {
            if (cameraRequested.get(port) != 0) setCameraCapture(port, true);
        }
    }

    void close() {
        paused = true;
        microphoneRequested = false;
        for (int port = 0; port < cameraRequested.length(); port++) {
            int index = port;
            cameraRequested.set(index, 0);
            cameraHandler.post(() -> stopCamera(index));
        }
        stopMicrophone();
        cameraThread.quitSafely();
    }

    private boolean hasPermission(String permission) {
        return activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void startCamera(int port) {
        if (cameraRequested.get(port) == 0 || paused) return;
        cameraHandler.post(() -> {
            if (cameraRequested.get(port) == 0 || paused || cameras[port] != null) return;
            try {
                CameraManager manager = (CameraManager) activity.getSystemService(Context.CAMERA_SERVICE);
                String id = cameraId(manager, port);
                CameraCharacteristics characteristics = manager.getCameraCharacteristics(id);
                StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                Size size = chooseSize(map == null ? null : map.getOutputSizes(ImageFormat.YUV_420_888));
                if (size == null) throw new CameraAccessException(CameraAccessException.CAMERA_ERROR, "No YUV camera output size");
                ImageReader reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
                reader.setOnImageAvailableListener(source -> {
                    Image image = source.acquireLatestImage();
                    if (image == null) return;
                    try {
                        Game.nativeCameraFrame(port, image.getWidth(), image.getHeight(), yuv420ToRgb(image));
                    } finally {
                        image.close();
                    }
                }, cameraHandler);
                imageReaders[port] = reader;
                manager.openCamera(id, new CameraDevice.StateCallback() {
                    @Override public void onOpened(CameraDevice camera) {
                        if (cameraRequested.get(port) == 0 || paused) {
                            camera.close();
                            return;
                        }
                        cameras[port] = camera;
                        try {
                            camera.createCaptureSession(List.of(reader.getSurface()), new CameraCaptureSession.StateCallback() {
                                @Override public void onConfigured(CameraCaptureSession session) {
                                    if (cameraRequested.get(port) == 0 || paused) {
                                        session.close();
                                        return;
                                    }
                                    sessions[port] = session;
                                    try {
                                        CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                                        request.addTarget(reader.getSurface());
                                        session.setRepeatingRequest(request.build(), null, cameraHandler);
                                        Log.i("ApricotNative", "Camera capture started on port " + port
                                                + " at " + size.getWidth() + "x" + size.getHeight());
                                    } catch (CameraAccessException error) {
                                        Log.e("ApricotNative", "Could not start camera capture on port " + port, error);
                                        stopCamera(port);
                                    }
                                }

                                @Override public void onConfigureFailed(CameraCaptureSession session) {
                                    Log.e("ApricotNative", "Android rejected the camera capture session on port " + port);
                                    stopCamera(port);
                                }
                            }, cameraHandler);
                        } catch (CameraAccessException error) {
                            Log.e("ApricotNative", "Could not configure camera capture on port " + port, error);
                            stopCamera(port);
                        }
                    }

                    @Override public void onDisconnected(CameraDevice camera) {
                        Log.w("ApricotNative", "Android camera disconnected on port " + port);
                        stopCamera(port);
                    }

                    @Override public void onError(CameraDevice camera, int error) {
                        Log.e("ApricotNative", "Android camera error " + error + " on port " + port);
                        stopCamera(port);
                    }
                }, cameraHandler);
            } catch (CameraAccessException | SecurityException | IllegalArgumentException | IllegalStateException error) {
                Log.e("ApricotNative", "Could not start camera capture on port " + port, error);
                stopCamera(port);
                if (!hasPermission(Manifest.permission.CAMERA)) explain(Manifest.permission.CAMERA);
            }
        });
    }

    private static String cameraId(CameraManager manager, int port) throws CameraAccessException {
        String fallback = null;
        int facing = port == 1 ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        for (String id : manager.getCameraIdList()) {
            Integer lensFacing = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (lensFacing != null && lensFacing == facing) return id;
            if (fallback == null) fallback = id;
        }
        if (fallback != null) return fallback;
        throw new CameraAccessException(CameraAccessException.CAMERA_ERROR, "No Android camera is available");
    }

    private static Size chooseSize(Size[] sizes) {
        Size best = null;
        int bestDistance = Integer.MAX_VALUE;
        if (sizes == null) return null;
        for (Size size : sizes) {
            if (size.getWidth() > 1920 || size.getHeight() > 1080) continue;
            int distance = Math.min(
                    Math.abs(size.getWidth() - 640) + Math.abs(size.getHeight() - 480),
                    Math.abs(size.getWidth() - 480) + Math.abs(size.getHeight() - 640));
            if (distance < bestDistance) {
                best = size;
                bestDistance = distance;
            }
        }
        return best;
    }

    private void stopCamera(int port) {
        CameraCaptureSession session = sessions[port];
        sessions[port] = null;
        if (session != null) session.close();
        CameraDevice camera = cameras[port];
        cameras[port] = null;
        if (camera != null) camera.close();
        ImageReader reader = imageReaders[port];
        imageReaders[port] = null;
        if (reader != null) reader.close();
        Game.nativeCameraUnavailable(port);
    }

    private synchronized void startMicrophone() {
        if (paused || !microphoneRequested || audioRecord != null) return;
        int minimum = AudioRecord.getMinBufferSize(
                48000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) {
            Log.e("ApricotNative", "Android could not provide a microphone buffer size");
            return;
        }
        AudioRecord recorder = null;
        try {
            recorder = new AudioRecord(
                    MediaRecorder.AudioSource.MIC, 48000, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minimum, 9600));
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                recorder.release();
                Log.e("ApricotNative", "Android microphone did not initialize");
                return;
            }
            recorder.startRecording();
            audioRecord = recorder;
            microphoneRunning = true;
            AudioRecord started = recorder;
            microphoneThread = new Thread(() -> readMicrophone(started), "ApricotMicrophone");
            microphoneThread.start();
            Log.i("ApricotNative", "Microphone capture started");
        } catch (SecurityException error) {
            if (recorder != null) recorder.release();
            Log.w("ApricotNative", "Microphone permission is unavailable", error);
            explain(Manifest.permission.RECORD_AUDIO);
        } catch (RuntimeException error) {
            if (recorder != null) recorder.release();
            Log.e("ApricotNative", "Could not start microphone capture", error);
        }
    }

    private void readMicrophone(AudioRecord recorder) {
        short[] pcm = new short[480];
        while (microphoneRunning) {
            int count = recorder.read(pcm, 0, pcm.length, AudioRecord.READ_BLOCKING);
            if (!microphoneRunning) break;
            if (count < 0) {
                Log.e("ApricotNative", "Android microphone read failed: " + count);
                break;
            }
            if (count == 0) continue;
            float[] samples = new float[count];
            for (int i = 0; i < count; i++) samples[i] = pcm[i] / 32768.0f;
            Game.nativeMicrophoneSamples(samples);
        }
    }

    private synchronized void stopMicrophone() {
        microphoneRunning = false;
        AudioRecord recorder = audioRecord;
        audioRecord = null;
        if (recorder != null) {
            try {
                recorder.stop();
            } catch (IllegalStateException error) {
                Log.w("ApricotNative", "Microphone was already stopped", error);
            }
            recorder.release();
        }
        Thread thread = microphoneThread;
        microphoneThread = null;
        if (thread != null && thread != Thread.currentThread()) {
            try {
                thread.join(250);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                Log.w("ApricotNative", "Interrupted while stopping microphone capture", error);
            }
        }
    }

    private void onUi(Runnable action) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        activity.runOnUiThread(action);
    }

    private void explain(String permission) {
        String message = Manifest.permission.CAMERA.equals(permission)
                ? "Camera permission is needed for camera-enabled games."
                : "Microphone permission is needed for microphone-enabled games.";
        onUi(() -> Toast.makeText(activity, message, Toast.LENGTH_LONG).show());
    }

    private static byte[] yuv420ToRgb(Image image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int pixels = width * height;
        byte[] rgb = new byte[pixels * 3];
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer yPlane = planes[0].getBuffer();
        ByteBuffer uPlane = planes[1].getBuffer();
        ByteBuffer vPlane = planes[2].getBuffer();
        int yRowStride = planes[0].getRowStride();
        int uRowStride = planes[1].getRowStride();
        int vRowStride = planes[2].getRowStride();
        int yPixelStride = planes[0].getPixelStride();
        int uPixelStride = planes[1].getPixelStride();
        int vPixelStride = planes[2].getPixelStride();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int yy = (yPlane.get(y * yRowStride + x * yPixelStride) & 0xFF) - 16;
                int u = (uPlane.get((y >> 1) * uRowStride + (x >> 1) * uPixelStride) & 0xFF) - 128;
                int v = (vPlane.get((y >> 1) * vRowStride + (x >> 1) * vPixelStride) & 0xFF) - 128;
                int c = Math.max(0, yy);
                int at = (y * width + x) * 3;
                rgb[at] = (byte) clamp((298 * c + 409 * v + 128) >> 8);
                rgb[at + 1] = (byte) clamp((298 * c - 100 * u - 208 * v + 128) >> 8);
                rgb[at + 2] = (byte) clamp((298 * c + 516 * u + 128) >> 8);
            }
        }
        return rgb;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
