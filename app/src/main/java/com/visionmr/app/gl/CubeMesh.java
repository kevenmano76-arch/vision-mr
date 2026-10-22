package com.visionmr.app.gl;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Cubo unitário centrado na origem (lado = 1), com posição e normal por vértice.
 * Cada vértice ocupa 6 floats: x, y, z, nx, ny, nz.
 */
public final class CubeMesh {

    public static final int VERTEX_COUNT = 36;
    private static final int FLOATS_PER_VERTEX = 6;

    private final FloatBuffer buffer;

    public CubeMesh() {
        float[] data = buildVertices();
        buffer = ByteBuffer.allocateDirect(data.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        buffer.put(data);
        buffer.position(0);
    }

    /** Desenha o cubo usando os atributos de posição e normal do programa atual. */
    public void draw(int positionAttribute, int normalAttribute) {
        int stride = FLOATS_PER_VERTEX * 4;

        buffer.position(0);
        GLES20.glEnableVertexAttribArray(positionAttribute);
        GLES20.glVertexAttribPointer(positionAttribute, 3, GLES20.GL_FLOAT, false, stride, buffer);

        buffer.position(3);
        GLES20.glEnableVertexAttribArray(normalAttribute);
        GLES20.glVertexAttribPointer(normalAttribute, 3, GLES20.GL_FLOAT, false, stride, buffer);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, VERTEX_COUNT);

        GLES20.glDisableVertexAttribArray(positionAttribute);
        GLES20.glDisableVertexAttribArray(normalAttribute);
    }

    private static float[] buildVertices() {
        final float h = 0.5f;
        // Cada face: normal (3 floats) + 4 cantos (12 floats), em ordem de triângulo.
        float[][] faces = {
                {  1, 0, 0,   h, -h,  h,   h, -h, -h,   h,  h, -h,   h,  h,  h },
                { -1, 0, 0,  -h, -h, -h,  -h, -h,  h,  -h,  h,  h,  -h,  h, -h },
                {  0, 1, 0,  -h,  h,  h,   h,  h,  h,   h,  h, -h,  -h,  h, -h },
                {  0,-1, 0,  -h, -h, -h,   h, -h, -h,   h, -h,  h,  -h, -h,  h },
                {  0, 0, 1,  -h, -h,  h,   h, -h,  h,   h,  h,  h,  -h,  h,  h },
                {  0, 0,-1,   h, -h, -h,  -h, -h, -h,  -h,  h, -h,   h,  h, -h },
        };
        int[] order = {0, 1, 2, 0, 2, 3};

        float[] out = new float[VERTEX_COUNT * FLOATS_PER_VERTEX];
        int idx = 0;
        for (float[] face : faces) {
            for (int corner : order) {
                int base = 3 + corner * 3;
                out[idx++] = face[base];
                out[idx++] = face[base + 1];
                out[idx++] = face[base + 2];
                out[idx++] = face[0];
                out[idx++] = face[1];
                out[idx++] = face[2];
            }
        }
        return out;
    }
}
