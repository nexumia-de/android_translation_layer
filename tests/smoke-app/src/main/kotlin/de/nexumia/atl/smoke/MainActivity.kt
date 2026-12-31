// Test app of the CI smoke test (tools/ci-smoke/run.sh): a SurfaceView inside Jetpack Compose that
// an own thread keeps drawing with OpenGL ES, so every frame looks different from the one before.
// Compose itself never changes after its first composition: only the surface's new frames can
// change the picture (regression test for "SurfaceView: a new frame invalidates the view").
//
// The string extra "mode" (android-translation-layer -e mode=...) makes the app fail on purpose, so
// the smoke test can show that its checks trip:
//   frames  draw a new frame every 100 ms (default)
//   stall   draw one frame, then none
//   blank   one colour in the whole window, no SurfaceView
//   crash   throw in onCreate
//   domains look up servers, connect to a fixed address and load a page in a WebView, for the
//           domain filter's test (flatpak/domain-filter-test.sh)
package de.nexumia.atl.smoke

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Bundle
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

const val TAG = "SMOKE"

class MainActivity : ComponentActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		val mode = intent.getStringExtra("mode") ?: "frames"
		Log.i(TAG, "mode $mode")
		if (mode == "crash")
			throw IllegalStateException("smoke test: crash on purpose")
		if (mode == "domains")
			Thread(::domains, "smoke-domains").start()
		setContent {
			if (mode == "domains") {
				AndroidView(
					factory = { context ->
						WebView(context).apply {
							webViewClient = WebViewClient()
							settings.javaScriptEnabled = true
							loadDataWithBaseURL(
								"https://smoke.invalid/",
								"<p>domain filter</p><img src=\"https://api.amplitude.com/atl-smoke.png\">" +
									"<script>navigator.sendBeacon(\"https://analytics.eu.adjust.com/atl-smoke\", \"x\")</script>",
								"text/html", "utf-8", null,
							)
						}
					},
					modifier = Modifier.fillMaxSize(),
				)
			} else if (mode == "blank") {
				Box(Modifier.fillMaxSize().background(Color.Black))
			} else {
				Column(Modifier.fillMaxSize().background(Color(0xFF14323C))) {
					BasicText(
						"SurfaceView in Compose",
						Modifier.padding(16.dp),
						style = TextStyle(color = Color.White, fontSize = 20.sp),
					)
					AndroidView(
						factory = { context -> FrameView(context, mode == "stall") },
						modifier = Modifier.fillMaxWidth().weight(1f),
					)
					Box(Modifier.fillMaxWidth().height(48.dp).background(Color(0xFFE0A030)))
				}
			}
		}
	}
}

// what the app sees of blocked and allowed servers; without network only the filter's answers differ
private fun domains() {
	for (name in listOf("app-measurement.com", "api.mixpanel.com", "example.com")) {
		val result = try {
			InetAddress.getByName(name).hostAddress
		} catch (e: Exception) {
			e.javaClass.simpleName
		}
		Log.i(TAG, "lookup $name: $result")
	}
	for (address in listOf("192.0.2.1", "192.0.2.2")) {
		val result = try {
			Socket().use { it.connect(InetSocketAddress(address, 80), 1000) }
			"connected"
		} catch (e: Exception) {
			"${e.javaClass.simpleName} ${e.message}"
		}
		Log.i(TAG, "connect $address: $result")
	}
}

class FrameView(context: Context, private val stall: Boolean) : SurfaceView(context), SurfaceHolder.Callback {
	private var thread: Thread? = null

	@Volatile
	private var running = false

	@Volatile
	private var surfaceWidth = 0

	@Volatile
	private var surfaceHeight = 0

	init {
		holder.addCallback(this)
	}

	override fun surfaceCreated(holder: SurfaceHolder) {
		running = true
		thread = Thread({ render(holder) }, "smoke-render").also { it.start() }
	}

	override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
		surfaceWidth = width
		surfaceHeight = height
	}

	override fun surfaceDestroyed(holder: SurfaceHolder) {
		running = false
		thread?.join()
		thread = null
	}

	private fun render(holder: SurfaceHolder) {
		val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
		check(EGL14.eglInitialize(display, IntArray(2), 0, IntArray(2), 1)) { "eglInitialize" }
		val configs = arrayOfNulls<EGLConfig>(1)
		val count = IntArray(1)
		val attributes = intArrayOf(
			EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
			EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
			EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
			EGL14.EGL_NONE,
		)
		check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0) { "eglChooseConfig" }
		val context = EGL14.eglCreateContext(
			display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
		)
		val surface = EGL14.eglCreateWindowSurface(display, configs[0], holder.surface, intArrayOf(EGL14.EGL_NONE), 0)
		check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent" }
		while (running && surfaceWidth == 0)
			Thread.sleep(10)
		Log.i(TAG, "surface ${surfaceWidth}x$surfaceHeight")

		var frame = 0
		while (running) {
			drawFrame(frame, surfaceWidth, surfaceHeight)
			EGL14.eglSwapBuffers(display, surface)
			frame++
			if (frame == 1 || frame % 10 == 0)
				Log.i(TAG, "frame $frame")
			if (stall) {
				Log.i(TAG, "stall: no more frames")
				while (running)
					Thread.sleep(100)
			}
			Thread.sleep(100)
		}
		EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
		EGL14.eglDestroySurface(display, surface)
		EGL14.eglDestroyContext(display, context)
	}

	// Four colour bands whose colours rotate with every frame, a white bar that moves up and a
	// black one that moves to the right: the same picture comes back only after 2220 frames.
	private fun drawFrame(frame: Int, width: Int, height: Int) {
		val colors = arrayOf(
			floatArrayOf(0.85f, 0.15f, 0.15f), floatArrayOf(0.15f, 0.7f, 0.2f),
			floatArrayOf(0.15f, 0.3f, 0.85f), floatArrayOf(0.8f, 0.2f, 0.8f),
		)
		GLES20.glViewport(0, 0, width, height)
		GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
		for (band in 0 until 4) {
			val color = colors[(band + frame) % 4]
			GLES20.glScissor(band * width / 4, 0, width / 4 + 1, height)
			GLES20.glClearColor(color[0], color[1], color[2], 1f)
			GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
		}
		GLES20.glScissor(0, (frame % 15) * height / 15, width, height / 15)
		GLES20.glClearColor(1f, 1f, 1f, 1f)
		GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
		GLES20.glScissor((frame % 37) * width / 37, 0, width / 37, height)
		GLES20.glClearColor(0f, 0f, 0f, 1f)
		GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
		GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
	}
}
