package com.visionmr.app.gl;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Quadrado unitário no plano XY, centrado na origem (lado = 1), virado para +Z.
 * Cada vértice: x, y, z, u, v. A textura tem a linha 0 no topo do quad.
 */
public final class QuadMesh {

    private static final float[] DATA = {
            -0.5f,  0.5f, 0f, 0f, 0f,
            -0.5f, -0.5f, 0f, 0f, 1f,
             0.5f, -0.5f, 0f, 1f, 1f,
            -0.5f,  0.5f, 0f, 0f, 0f,
             0.5f, -0.5f, 0f, 1f, 1f,
             0.5f,  0.5f, 0f, 1f, 0f,
    };

    private final FloatBuffer buffer;

    public QuadMesh() {
        buffer = ByteBuffer.allocateDirect(DATA.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        buffer.put(DATA);
        buffer.position(0);
    }

    public void draw(int positionAttr, int texCoordAttr) {
        int stride = 5 * 4;
        buffer.position(0);
        GLES20.glEnableVertexAttribArray(positionAttr);
        GLES20.glVertexAttribPointer(positionAttr, 3, GLES20.GL_FLOAT, false, stride, buffer);
        buffer.position(3);
        GLES20.glEnableVertexAttribArray(texCoordAttr);
        GLES20.glVertexAttribPointer(texCoordAttr, 2, GLES20.GL_FLOAT, false, stride, buffer);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6);
        GLES20.glDisableVertexAttribArray(positionAttr);
        GLES20.glDisableVertexAttribArray(texCoordAttr);
    }
}
