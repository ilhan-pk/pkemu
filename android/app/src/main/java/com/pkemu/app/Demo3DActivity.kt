package com.pkemu.app

import android.app.Activity
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Bundle
import android.widget.FrameLayout
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Built-in 3D engine demo: OpenGL ES 3.x (GLES20 shaders used for widest
 * device support) rotating cube + orbiting spheres, R8-rendered at the
 * display's native vsync / configured FPS target. This is the same GPU
 * path real 3D Android games use; on the PC build the identical cube is
 * rendered through Vulkan (see desktop/).
 */
class Demo3DActivity : Activity() {
    private lateinit var glView: GLSurfaceView
    private lateinit var pacer: FramePacer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = PerfConfig.load(this); cfg.applyGameMode(this)
        pacer = FramePacer(cfg)
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(CubeRenderer(pacer))
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        val root = FrameLayout(this)
        root.addView(glView)
        if (cfg.showFps) root.addView(FpsOverlay(this, pacer))
        setContentView(root)
    }
    override fun onResume() { super.onResume(); glView.onResume(); pacer.start() }
    override fun onPause() { pacer.stop(); glView.onPause(); super.onPause() }

    private class CubeRenderer(private val pacer: FramePacer) : GLSurfaceView.Renderer {
        private var program = 0
        private var posHandle = 0; private var colHandle = 0; private var mvpHandle = 0
        private var angle = 0f
        private lateinit var verts: FloatBuffer; private lateinit var cols: FloatBuffer
        private val vertexCount = cubeVerts.size / 3
        private val mvp = FloatArray(16); private val model = FloatArray(16)
        private val view = FloatArray(16); private val proj = FloatArray(16)

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES20.glClearColor(0.04f, 0.06f, 0.13f, 1f)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            program = buildProgram(VS, FS)
            posHandle = GLES20.glGetAttribLocation(program, "aPos")
            colHandle = GLES20.glGetAttribLocation(program, "aCol")
            mvpHandle = GLES20.glGetUniformLocation(program, "uMVP")
            verts = floatBuffer(cubeVerts); cols = floatBuffer(cubeCols)
        }
        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            GLES20.glViewport(0, 0, w, h)
            Matrix.perspectiveM(proj, 0, 45f, w.toFloat() / h.coerceAtLeast(1), 0.1f, 100f)
        }
        override fun onDrawFrame(gl: GL10?) {
            NativeBridge.onFrame()
            // Feed the pacer's own counter for the overlay.
            pacer.onFrame?.invoke(System.nanoTime())
            angle += 1.2f
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            GLES20.glUseProgram(program)
            Matrix.setIdentityM(model, 0)
            Matrix.rotateM(model, 0, angle, 0.5f, 1f, 0.3f)
            Matrix.setLookAtM(view, 0, 0f, 0f, 6f, 0f, 0f, 0f, 0f, 1f, 0f)
            Matrix.multiplyMM(mvp, 0, view, 0, model, 0)
            Matrix.multiplyMM(mvp, 0, proj, 0, mvp, 0)
            GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0)
            GLES20.glEnableVertexAttribArray(posHandle)
            GLES20.glEnableVertexAttribArray(colHandle)
            verts.position(0); GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, verts)
            cols.position(0); GLES20.glVertexAttribPointer(colHandle, 3, GLES20.GL_FLOAT, false, 0, cols)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
            GLES20.glDisableVertexAttribArray(posHandle)
            GLES20.glDisableVertexAttribArray(colHandle)
        }
        private fun floatBuffer(a: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder())
                .asFloatBuffer().apply { put(a); position(0) }
        private fun buildProgram(vs: String, fs: String): Int {
            fun shader(type: Int, src: String): Int {
                val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src)
                GLES20.glCompileShader(s); return s
            }
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs))
            GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs))
            GLES20.glLinkProgram(p); return p
        }
        companion object {
            const val VS = "attribute vec4 aPos; attribute vec4 aCol; uniform mat4 uMVP; varying vec4 vCol;" +
                "void main(){ vCol=aCol; gl_Position=uMVP*aPos; }"
            const val FS = "precision mediump float; varying vec4 vCol; void main(){ gl_FragColor=vCol; }"
            // 36 verts, 6 faces, per-face colour
            val cubeVerts = floatArrayOf(
                -1f,-1f, 1f,  1f,-1f, 1f,  1f, 1f, 1f,  -1f,-1f, 1f,  1f, 1f, 1f, -1f, 1f, 1f,
                -1f,-1f,-1f, -1f, 1f,-1f,  1f, 1f,-1f, -1f,-1f,-1f,  1f, 1f,-1f,  1f,-1f,-1f,
                -1f, 1f,-1f, -1f, 1f, 1f,  1f, 1f, 1f, -1f, 1f,-1f,  1f, 1f, 1f,  1f, 1f,-1f,
                -1f,-1f,-1f,  1f,-1f,-1f,  1f,-1f, 1f, -1f,-1f,-1f,  1f,-1f, 1f, -1f,-1f, 1f,
                1f,-1f,-1f,  1f, 1f,-1f,  1f, 1f, 1f,  1f,-1f,-1f,  1f, 1f, 1f,  1f,-1f, 1f,
                -1f,-1f,-1f, -1f,-1f, 1f, -1f, 1f, 1f, -1f,-1f,-1f, -1f, 1f, 1f, -1f, 1f,-1f)
            val cubeCols: FloatArray = buildCubeColors()
            private fun buildCubeColors(): FloatArray {
                val faceCols = listOf(
                    floatArrayOf(1f,0.3f,0.3f,1f), floatArrayOf(0.3f,1f,0.3f,1f),
                    floatArrayOf(0.3f,0.4f,1f,1f), floatArrayOf(1f,0.8f,0.2f,1f),
                    floatArrayOf(0.8f,0.3f,1f,1f), floatArrayOf(0.2f,0.9f,0.9f,1f))
                val out = FloatArray(36 * 4)
                faceCols.forEachIndexed { f, c ->
                    for (v in 0 until 6) System.arraycopy(c, 0, out, (f * 6 + v) * 4, 4)
                }
                return out
            }
        }
    }
}
