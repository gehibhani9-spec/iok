package com.holoai.assistant.ui.holo

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.holoai.assistant.ai.HoloOrbState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun HoloOrbView(
    orbState: HoloOrbState,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            HoloOrbGLSurfaceView(context).apply {
                setOrbState(orbState)
            }
        },
        update = { view ->
            view.setOrbState(orbState)
        }
    )
}

class HoloOrbGLSurfaceView(context: Context) : GLSurfaceView(context) {
    private val renderer: HoloOrbRenderer
    private var prevX = 0f
    private var prevY = 0f

    init {
        setEGLContextClientVersion(2)
        setZOrderOnTop(false)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        renderer = HoloOrbRenderer()
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun setOrbState(state: HoloOrbState) {
        renderer.targetState = state
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                prevX = event.x
                prevY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - prevX
                val dy = event.y - prevY
                prevX = event.x
                prevY = event.y
                renderer.touchYaw += dx * 0.4f
                renderer.touchPitch += dy * 0.4f
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

private class HoloOrbRenderer : GLSurfaceView.Renderer {
    @Volatile
    var targetState: HoloOrbState = HoloOrbState.IDLE

    @Volatile
    var touchYaw: Float = 0f

    @Volatile
    var touchPitch: Float = 0f

    private var program = 0
    private var mvpHandle = 0
    private var colorHandle = 0
    private var timeHandle = 0
    private var pulseHandle = 0
    private var pointSizeHandle = 0
    private var posHandle = 0

    private lateinit var sphereEdgeBuffer: FloatBuffer
    private var sphereVertexCount = 0

    private lateinit var coreEdgeBuffer: FloatBuffer
    private var coreVertexCount = 0

    private lateinit var ringBuffers: List<FloatBuffer>
    private var ringVertexCount = 0

    private lateinit var particleBuffer: FloatBuffer
    private var particleCount = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var startTimeNs = System.nanoTime()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vShader)
            GLES20.glAttachShader(it, fShader)
            GLES20.glLinkProgram(it)
        }

        posHandle = GLES20.glGetAttribLocation(program, "aPosition")
        mvpHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
        timeHandle = GLES20.glGetUniformLocation(program, "uTime")
        pulseHandle = GLES20.glGetUniformLocation(program, "uPulse")
        pointSizeHandle = GLES20.glGetUniformLocation(program, "uPointSize")

        val outerEdges = buildGeodesicEdges(radius = 1.05f, subdivisions = 2)
        sphereVertexCount = outerEdges.size / 3
        sphereEdgeBuffer = toFloatBuffer(outerEdges)

        val innerEdges = buildGeodesicEdges(radius = 0.55f, subdivisions = 1)
        coreVertexCount = innerEdges.size / 3
        coreEdgeBuffer = toFloatBuffer(innerEdges)

        val ringSegments = 96
        ringVertexCount = ringSegments + 1
        ringBuffers = listOf(
            toFloatBuffer(buildRing(1.38f, ringSegments)),
            toFloatBuffer(buildRing(1.52f, ringSegments)),
            toFloatBuffer(buildRing(1.68f, ringSegments))
        )

        val particles = buildParticles(220)
        particleCount = particles.size / 3
        particleBuffer = toFloatBuffer(particles)
        startTimeNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = if (height > 0) width.toFloat() / height.toFloat() else 1f
        Matrix.perspectiveM(projMatrix, 0, 42f, ratio, 0.5f, 20f)
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, 5.2f, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        try {
            onDrawFrameInternal(gl)
        } catch (e: Exception) {
            // A rendering-thread exception must never take down the whole app.
        }
    }

    private fun onDrawFrameInternal(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)

        val t = (System.nanoTime() - startTimeNs) / 1_000_000_000f
        val state = targetState

        val speed = when (state) {
            HoloOrbState.IDLE -> 1.0f
            HoloOrbState.THINKING -> 2.8f
            HoloOrbState.STREAMING -> 2.1f
            HoloOrbState.EXECUTING -> 3.4f
        }
        val pulseAmp = when (state) {
            HoloOrbState.IDLE -> 0.03f
            HoloOrbState.THINKING -> 0.09f
            HoloOrbState.STREAMING -> 0.07f
            HoloOrbState.EXECUTING -> 0.11f
        }

        val (r, g, b) = when (state) {
            HoloOrbState.IDLE -> Triple(0.13f, 0.83f, 0.93f)       // Holo Cyan
            HoloOrbState.THINKING -> Triple(0.66f, 0.33f, 0.97f)   // Holo Violet
            HoloOrbState.STREAMING -> Triple(0.20f, 0.90f, 0.82f)  // Cyan-Mint
            HoloOrbState.EXECUTING -> Triple(0.06f, 0.73f, 0.51f)  // Holo Emerald
        }

        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glUniform1f(timeHandle, t * speed)
        GLES20.glUniform1f(pulseHandle, pulseAmp)
        GLES20.glUniform1f(pointSizeHandle, 5.5f)

        // 1. Outer Holographic Geodesic Sphere
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, t * 22f * speed + touchYaw, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, 18f + sin(t * 0.7f) * 12f + touchPitch, 1f, 0f, 0.3f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(colorHandle, r, g, b, 0.78f)
        GLES20.glLineWidth(2.2f)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, sphereEdgeBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, sphereVertexCount)

        // 2. Inner Counter-Rotating Energy Core
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, -t * 38f * speed + touchYaw, 0.3f, 1f, 0.2f)
        Matrix.rotateM(modelMatrix, 0, t * 26f, 1f, 0f, 0f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(colorHandle, 0.72f, 0.45f, 1.0f, 0.92f)
        GLES20.glLineWidth(2.8f)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, coreEdgeBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, coreVertexCount)

        // 3. Three Tilted 3D Orbital Rings
        val ringAngles = listOf(
            Triple(62f, 18f, t * 28f * speed),
            Triple(-55f, 35f, -t * 21f * speed),
            Triple(18f, -68f, t * 15f * speed)
        )
        ringBuffers.forEachIndexed { idx, buf ->
            val (rx, rz, spin) = ringAngles[idx]
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.rotateM(modelMatrix, 0, rx + touchPitch * 0.4f, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, rz, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, spin + touchYaw * 0.4f, 0f, 1f, 0f)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
            val alpha = 0.55f - idx * 0.1f
            GLES20.glUniform4f(colorHandle, r, g, b, alpha)
            GLES20.glLineWidth(2.0f)
            GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, buf)
            GLES20.glDrawArrays(GLES20.GL_LINE_STRIP, 0, ringVertexCount)
        }

        // 4. Floating 3D Holographic Particles
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, t * 10f * speed + touchYaw * 0.5f, 0f, 1f, 0f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(colorHandle, 0.55f, 0.95f, 1.0f, 0.65f)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, particleBuffer)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, particleCount)

        GLES20.glDisableVertexAttribArray(posHandle)
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun toFloatBuffer(arr: FloatArray): FloatBuffer {
        return ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(arr)
                position(0)
            }
    }

    private fun buildRing(radius: Float, segments: Int): FloatArray {
        val pts = FloatArray((segments + 1) * 3)
        for (i in 0..segments) {
            val angle = (2.0 * PI * i / segments).toFloat()
            pts[i * 3] = cos(angle) * radius
            pts[i * 3 + 1] = 0f
            pts[i * 3 + 2] = sin(angle) * radius
        }
        return pts
    }

    private fun buildParticles(count: Int): FloatArray {
        val pts = FloatArray(count * 3)
        val golden = PI * (3.0 - sqrt(5.0))
        for (i in 0 until count) {
            val y = 1f - (i / (count - 1f)) * 2f
            val r = sqrt(1f - y * y)
            val theta = (golden * i).toFloat()
            val dist = 1.35f + ((i % 7) * 0.14f)
            pts[i * 3] = cos(theta) * r * dist
            pts[i * 3 + 1] = y * dist
            pts[i * 3 + 2] = sin(theta) * r * dist
        }
        return pts
    }

    private fun buildGeodesicEdges(radius: Float, subdivisions: Int): FloatArray {
        val t = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
        val rawVerts = listOf(
            floatArrayOf(-1f, t, 0f), floatArrayOf(1f, t, 0f), floatArrayOf(-1f, -t, 0f), floatArrayOf(1f, -t, 0f),
            floatArrayOf(0f, -1f, t), floatArrayOf(0f, 1f, t), floatArrayOf(0f, -1f, -t), floatArrayOf(0f, 1f, -t),
            floatArrayOf(t, 0f, -1f), floatArrayOf(t, 0f, 1f), floatArrayOf(-t, 0f, -1f), floatArrayOf(-t, 0f, 1f)
        ).map { normalize(it) }

        var faces = listOf(
            Triple(0, 11, 5), Triple(0, 5, 1), Triple(0, 1, 7), Triple(0, 7, 10), Triple(0, 10, 11),
            Triple(1, 5, 9), Triple(5, 11, 4), Triple(11, 10, 2), Triple(10, 7, 6), Triple(7, 1, 8),
            Triple(3, 9, 4), Triple(3, 4, 2), Triple(3, 2, 6), Triple(3, 6, 8), Triple(3, 8, 9),
            Triple(4, 9, 5), Triple(2, 4, 11), Triple(6, 2, 10), Triple(8, 6, 7), Triple(9, 8, 1)
        )

        val verts = rawVerts.toMutableList()
        val midpointCache = HashMap<Long, Int>()

        fun midpoint(i1: Int, i2: Int): Int {
            val minI = minOf(i1, i2).toLong()
            val maxI = maxOf(i1, i2).toLong()
            val key = (minI shl 32) + maxI
            midpointCache[key]?.let { return it }
            val v1 = verts[i1]
            val v2 = verts[i2]
            val mid = normalize(floatArrayOf((v1[0] + v2[0]) / 2f, (v1[1] + v2[1]) / 2f, (v1[2] + v2[2]) / 2f))
            verts.add(mid)
            val idx = verts.lastIndex
            midpointCache[key] = idx
            return idx
        }

        repeat(subdivisions) {
            val next = ArrayList<Triple<Int, Int, Int>>(faces.size * 4)
            for ((a, b, c) in faces) {
                val ab = midpoint(a, b)
                val bc = midpoint(b, c)
                val ca = midpoint(c, a)
                next.add(Triple(a, ab, ca))
                next.add(Triple(b, bc, ab))
                next.add(Triple(c, ca, bc))
                next.add(Triple(ab, bc, ca))
            }
            faces = next
        }

        val edgeSet = HashSet<Long>()
        val edgeFloats = ArrayList<Float>()
        fun addEdge(i1: Int, i2: Int) {
            val minI = minOf(i1, i2).toLong()
            val maxI = maxOf(i1, i2).toLong()
            val key = (minI shl 32) + maxI
            if (edgeSet.add(key)) {
                val p1 = verts[i1]
                val p2 = verts[i2]
                edgeFloats.add(p1[0] * radius)
                edgeFloats.add(p1[1] * radius)
                edgeFloats.add(p1[2] * radius)
                edgeFloats.add(p2[0] * radius)
                edgeFloats.add(p2[1] * radius)
                edgeFloats.add(p2[2] * radius)
            }
        }

        for ((a, b, c) in faces) {
            addEdge(a, b)
            addEdge(b, c)
            addEdge(c, a)
        }
        return edgeFloats.toFloatArray()
    }

    private fun normalize(v: FloatArray): FloatArray {
        val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        return if (len > 0f) floatArrayOf(v[0] / len, v[1] / len, v[2] / len) else v
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMVPMatrix;
            uniform float uTime;
            uniform float uPulse;
            uniform float uPointSize;
            attribute vec4 aPosition;
            varying float vDepthGlow;
            void main() {
                float wave = 1.0 + uPulse * sin(uTime * 2.5 + aPosition.y * 4.0 + aPosition.x * 3.0);
                vec4 displaced = vec4(aPosition.xyz * wave, 1.0);
                gl_Position = uMVPMatrix * displaced;
                gl_PointSize = uPointSize;
                vDepthGlow = clamp(0.6 + 0.4 * sin(uTime * 2.0 + aPosition.y * 3.0), 0.35, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            varying float vDepthGlow;
            void main() {
                gl_FragColor = vec4(uColor.rgb * vDepthGlow, uColor.a);
            }
        """
    }
}
