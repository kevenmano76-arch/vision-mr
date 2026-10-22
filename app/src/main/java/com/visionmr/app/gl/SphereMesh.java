package com.visionmr.app.gl;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Esfera UV com raio 1, centrada na origem. Usada como céu (cenário "Espaço"),
 * desenhada por dentro. Vértice: x, y, z, u, v (textura equiretangular).
 */
public final class SphereMesh {

    private final FloatBuffer buffer;
    private final int vertexCount;

    public SphereMesh(int slices, int stacks) {
        int count = slices * stacks * 6;
        float[] data = new float[count * 5];
        int idx = 0;
        for (int i = 0; i < stacks; i++) {
            float v0 = (float) i / stacks;
            float v1 = (float) (i + 1) / stacks;
            double phi0 = Math.PI * v0;
            double phi1 = Math.PI * v1;
            for (int j = 0; j < slices; j++) {
                float u0 = (float) j / slices;
                float u1 = (float) (j + 1) / slices;
                double th0 = 2 * Math.PI * u0;
                double th1 = 2 * Math.PI * u1;
                // quatro cantos do retângulo (i, j)
                float[] a = point(phi0, th0, u0, v0);
                float[] b = point(phi1, th0, u0, v1);
                float[] c = point(phi1, th1, u1, v1);
                float[] d = point(phi0, th1, u1, v0);
                idx = put(data, idx, a);
                idx = put(data, idx, b);
                idx = put(data, idx, c);
                idx = put(data, idx, a);
                idx = put(data, idx, c);
                idx = put(data, idx, d);
            }
        }
        vertexCount = count;
        buffer = ByteBuffer.allocateDirect(data.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        buffer.put(data);
        buffer.position(0);
    }

    private static float[] point(double phi, double theta, float u, float v) {
        float x = (float) (Math.sin(phi) * Math.cos(theta));
        float y = (float) Math.cos(phi);
        float z = (float) (Math.sin(phi) * Math.sin(theta));
        return new float[] {x, y, z, u, v};
    }

    private static int put(float[] out, int idx, float[] p) {
        for (float f : p) out[idx++] = f;
        return idx;
    }

    public void draw(int positionAttr, int texCoordAttr) {
        int stride = 5 * 4;
        buffer.position(0);
        GLES20.glEnableVertexAttribArray(positionAttr);
        GLES20.glVertexAttribPointer(positionAttr, 3, GLES20.GL_FLOAT, false, stride, buffer);
        buffer.position(3);
        GLES20.glEnableVertexAttribArray(texCoordAttr);
        GLES20.glVertexAttribPointer(texCoordAttr, 2, GLES20.GL_FLOAT, false, stride, buffer);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount);
        GLES20.glDisableVertexAttribArray(positionAttr);
        GLES20.glDisableVertexAttribArray(texCoordAttr);
    }
}
