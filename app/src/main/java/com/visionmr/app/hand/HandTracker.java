package com.visionmr.app.hand;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.components.containers.Category;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult;

import java.util.ArrayList;
import java.util.List;

/**
 * Wrapper em Java do MediaPipe Hand Landmarker (modo LIVE_STREAM).
 * Entrega, para cada mão, 21 pontos normalizados (x, y em 0..1) e o lado (esquerda/direita).
 */
public final class HandTracker implements AutoCloseable {

    private static final String TAG = "HandTracker";

    public interface Listener {
        /** Chamado na thread do MediaPipe a cada frame processado. */
        void onHands(List<Hand> hands);
    }

    public static final class Hand {
        public final boolean isLeft;
        /** 21 pontos, cada um com x e y normalizados: [x0, y0, x1, y1, ...]. */
        public final float[] xy;

        Hand(boolean isLeft, float[] xy) {
            this.isLeft = isLeft;
            this.xy = xy;
        }
    }

    private final HandLandmarker landmarker;

    public HandTracker(Context context, Listener listener) {
        BaseOptions base = BaseOptions.builder()
                .setModelAssetPath("hand_landmarker.task")
                .build();

        HandLandmarker.HandLandmarkerOptions options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.5f)
                .setMinHandPresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setResultListener((HandLandmarkerResult result, MPImage input) ->
                        listener.onHands(convert(result)))
                .setErrorListener(e -> Log.e(TAG, "Erro no MediaPipe", e))
                .build();

        landmarker = HandLandmarker.createFromOptions(context, options);
    }

    /** Envia um frame (já rotacionado para ficar em pé). */
    public void detectAsync(Bitmap bitmap, long timestampMs) {
        MPImage image = new BitmapImageBuilder(bitmap).build();
        landmarker.detectAsync(image, timestampMs);
    }

    private static List<Hand> convert(HandLandmarkerResult result) {
        List<Hand> hands = new ArrayList<>();
        List<List<NormalizedLandmark>> landmarks = result.landmarks();
        for (int i = 0; i < landmarks.size(); i++) {
            List<NormalizedLandmark> points = landmarks.get(i);
            float[] xy = new float[points.size() * 2];
            for (int j = 0; j < points.size(); j++) {
                xy[j * 2] = points.get(j).x();
                xy[j * 2 + 1] = points.get(j).y();
            }
            boolean isLeft = false;
            if (i < result.handedness().size() && !result.handedness().get(i).isEmpty()) {
                Category category = result.handedness().get(i).get(0);
                isLeft = "Left".equalsIgnoreCase(category.categoryName());
            }
            hands.add(new Hand(isLeft, xy));
        }
        return hands;
    }

    @Override
    public void close() {
        landmarker.close();
    }
}
