package com.google.android.gms.maps.internal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.View;
import com.google.android.gms.maps.internal.MapsParcel.Camera;
import com.google.android.gms.maps.internal.MapsParcel.LatLng;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/*
 * The map of gstub's Google Maps: OpenStreetMap raster tiles (Web Mercator, like Google's
 * camera model) drawn on a Canvas, with markers, circles, polylines and polygons on top, and
 * pan, pinch and double-tap gestures. No tilt or rotation.
 *
 * Tiles come from ATL_MAPS_TILE_URL ({z}/{x}/{y}), by default OpenStreetMap's tile server, and
 * are kept in the app's cache directory. Only the visible area is requested.
 */
public class TileMapView extends View {
	private static final String TAG = "GmsMaps";
	static final String DEFAULT_TILE_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
	private static final String USER_AGENT = "android-translation-layer-gstub-maps/1.0 (+https://github.com/nexumia-de/android_translation_layer)";
	private static final long TILE_MAX_AGE = 14L * 24 * 3600 * 1000;
	static final int MAX_TILE_ZOOM = 19;
	private static final double EARTH_CIRCUMFERENCE = 40075016.686;

	private static ExecutorService loader;
	private static final LruCache<String, Bitmap> tiles = new LruCache<String, Bitmap>(96);
	private static final HashSet<String> pending = new HashSet<>();
	private static final HashMap<String, Long> failed = new HashMap<>();

	final GoogleMapImpl map;
	private final float density;
	private final String tileUrl;
	private final File cacheDir;
	private final Handler handler = new Handler(Looper.getMainLooper());
	int padLeft, padTop, padRight, padBottom;

	private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
	private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
	private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

	TileMapView(Context context, GoogleMapImpl map) {
		super(context);
		this.map = map;
		this.density = context.getResources().getDisplayMetrics().density > 0 ? context.getResources().getDisplayMetrics().density : 1;
		String url = System.getenv("ATL_MAPS_TILE_URL");
		this.tileUrl = url != null && !url.isEmpty() ? url : DEFAULT_TILE_URL;
		this.cacheDir = new File(context.getCacheDir(), "atl-maps-tiles");
		setClickable(true);
		setFocusable(true);
		synchronized (TileMapView.class) {
			if (loader == null)
				loader = Executors.newFixedThreadPool(3, new ThreadFactory() {
					@Override
					public Thread newThread(Runnable r) {
						Thread t = new Thread(r, "gms-maps-tiles");
						t.setDaemon(true);
						return t;
					}
				});
		}
	}

	float density() {
		return density;
	}

	/* --- projection --- */

	static double worldX(double lng) {
		return (lng + 180) / 360;
	}

	static double worldY(double lat) {
		double s = Math.sin(Math.toRadians(Math.max(-85.0511, Math.min(85.0511, lat))));
		return 0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI);
	}

	static double lat(double wy) {
		wy = Math.max(0, Math.min(1, wy));
		return Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * wy))));
	}

	static double lng(double wx) {
		return wx * 360 - 180;
	}

	/** Pixels per world unit at a zoom level. */
	double scale(float zoom) {
		return 256 * density * Math.pow(2, zoom);
	}

	int contentWidth() {
		int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
		return Math.max(1, w - padLeft - padRight);
	}

	int contentHeight() {
		int h = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
		return Math.max(1, h - padTop - padBottom);
	}

	float centerX() {
		return padLeft + contentWidth() / 2f;
	}

	float centerY() {
		return padTop + contentHeight() / 2f;
	}

	float[] toScreen(LatLng l, Camera c) {
		double s = scale(c.zoom);
		double dx = worldX(l.lng) - worldX(c.target.lng);
		if (dx > 0.5)
			dx -= 1;
		else if (dx < -0.5)
			dx += 1;
		double dy = worldY(l.lat) - worldY(c.target.lat);
		return new float[] {(float)(centerX() + dx * s), (float)(centerY() + dy * s)};
	}

	LatLng fromScreen(float x, float y, Camera c) {
		double s = scale(c.zoom);
		double wx = worldX(c.target.lng) + (x - centerX()) / s;
		double wy = worldY(c.target.lat) + (y - centerY()) / s;
		return new LatLng(lat(wy), lng(wx));
	}

	/** The target that puts `at` at screen point (x, y) with the zoom of c. */
	LatLng targetKeeping(LatLng at, float x, float y, Camera c) {
		double s = scale(c.zoom);
		double wx = worldX(at.lng) - (x - centerX()) / s;
		double wy = worldY(at.lat) - (y - centerY()) / s;
		return new LatLng(lat(wy), lng(wx));
	}

	/** Camera showing the bounds in a w x h area with padding (newLatLngBounds). */
	static Camera fit(LatLng sw, LatLng ne, int w, int h, int padding, float density, Camera cur) {
		double x0 = worldX(sw.lng), x1 = worldX(ne.lng);
		if (x1 < x0)
			x1 += 1;
		double y0 = worldY(ne.lat), y1 = worldY(sw.lat);
		double aw = Math.max(1, w - 2 * padding), ah = Math.max(1, h - 2 * padding);
		double dx = Math.max(1e-9, x1 - x0), dy = Math.max(1e-9, y1 - y0);
		double zoom = Math.log(Math.min(aw / dx, ah / dy) / (256 * density)) / Math.log(2);
		LatLng target = new LatLng(lat((y0 + y1) / 2), lng((x0 + x1) / 2));
		return new Camera(target, (float)Math.max(0, Math.min(21, zoom)), 0, 0);
	}

	/* --- drawing --- */

	@Override
	public void onDraw(Canvas canvas) {
		int w = getWidth(), h = getHeight();
		Camera c = map.camera;
		canvas.drawColor(0xffe8e4dc);
		int zi = Math.max(0, Math.min(MAX_TILE_ZOOM, (int)Math.floor(c.zoom + 0.5)));
		int n = 1 << zi;
		double s = scale(c.zoom);
		double ts = s / n;
		double ox = centerX() - worldX(c.target.lng) * s;
		double oy = centerY() - worldY(c.target.lat) * s;
		int tx0 = (int)Math.floor(-ox / ts), tx1 = (int)Math.floor((w - ox) / ts);
		int ty0 = Math.max(0, (int)Math.floor(-oy / ts)), ty1 = Math.min(n - 1, (int)Math.floor((h - oy) / ts));
		boolean complete = true;
		RectF dst = new RectF();
		Rect src = new Rect();
		for (int ty = ty0; ty <= ty1; ty++) {
			for (int tx = tx0; tx <= tx1; tx++) {
				int x = ((tx % n) + n) % n;
				dst.set((float)(ox + tx * ts), (float)(oy + ty * ts), (float)(ox + (tx + 1) * ts), (float)(oy + (ty + 1) * ts));
				/* round to whole pixels so neighbouring tiles leave no seams */
				dst.set(Math.round(dst.left), Math.round(dst.top), Math.round(dst.right), Math.round(dst.bottom));
				Bitmap b = tile(zi, x, ty);
				if (b != null) {
					canvas.drawBitmap(b, null, dst, tilePaint);
					continue;
				}
				complete = false;
				/* a cached parent tile, scaled up, until this one arrives */
				for (int k = 1; k <= 4 && zi - k >= 0; k++) {
					Bitmap p = tiles.get(key(zi - k, x >> k, ty >> k));
					if (p == null)
						continue;
					int size = p.getWidth() >> k;
					int sx = (x & ((1 << k) - 1)) * size, sy = (ty & ((1 << k) - 1)) * size;
					src.set(sx, sy, sx + size, sy + size);
					canvas.drawBitmap(p, src, dst, tilePaint);
					break;
				}
			}
		}
		drawShapes(canvas, c);
		drawMarkers(canvas, c);
		drawAttribution(canvas, w, h);
		if (complete)
			map.tilesComplete();
	}

	private void drawShapes(Canvas canvas, Camera c) {
		ArrayList<ShapeImpl> shapes = new ArrayList<>(map.shapes);
		Collections.sort(shapes, new Comparator<ShapeImpl>() {
			@Override
			public int compare(ShapeImpl a, ShapeImpl b) {
				return Float.compare(a.zIndex, b.zIndex);
			}
		});
		for (ShapeImpl sh : shapes) {
			if (!sh.visible)
				continue;
			if (sh.kind == ShapeImpl.CIRCLE) {
				float[] p = toScreen(sh.center, c);
				float r = (float)(sh.radius / (EARTH_CIRCUMFERENCE * Math.cos(Math.toRadians(sh.center.lat))) * scale(c.zoom));
				fillAndStroke(canvas, sh, null, p[0], p[1], r);
			} else if (sh.points.size() > 1) {
				Path path = new Path();
				for (int i = 0; i < sh.points.size(); i++) {
					float[] p = toScreen(sh.points.get(i), c);
					if (i == 0)
						path.moveTo(p[0], p[1]);
					else
						path.lineTo(p[0], p[1]);
				}
				if (sh.kind == ShapeImpl.POLYGON)
					path.close();
				fillAndStroke(canvas, sh, path, 0, 0, 0);
			}
		}
	}

	private void fillAndStroke(Canvas canvas, ShapeImpl sh, Path path, float cx, float cy, float r) {
		if (sh.kind != ShapeImpl.POLYLINE && Color.alpha(sh.fillColor) != 0) {
			shapePaint.setStyle(Paint.Style.FILL);
			shapePaint.setColor(sh.fillColor);
			if (path != null)
				canvas.drawPath(path, shapePaint);
			else
				canvas.drawCircle(cx, cy, r, shapePaint);
		}
		if (sh.width > 0 && Color.alpha(sh.strokeColor) != 0) {
			shapePaint.setStyle(Paint.Style.STROKE);
			shapePaint.setStrokeWidth(sh.width);
			shapePaint.setStrokeJoin(Paint.Join.ROUND);
			shapePaint.setStrokeCap(Paint.Cap.ROUND);
			shapePaint.setColor(sh.strokeColor);
			if (path != null)
				canvas.drawPath(path, shapePaint);
			else
				canvas.drawCircle(cx, cy, r, shapePaint);
		}
	}

	ArrayList<MarkerImpl> markersByZ() {
		ArrayList<MarkerImpl> markers = new ArrayList<>(map.markers);
		Collections.sort(markers, new Comparator<MarkerImpl>() {
			@Override
			public int compare(MarkerImpl a, MarkerImpl b) {
				return Float.compare(a.zIndex, b.zIndex);
			}
		});
		return markers;
	}

	Bitmap icon(MarkerImpl m) {
		if (m.icon == null)
			m.icon = new BitmapDescriptorFactoryImpl.Descriptor();
		return m.icon.get(getContext(), density);
	}

	/** The marker's icon rectangle on the screen. */
	RectF markerRect(MarkerImpl m, Camera c) {
		Bitmap b = icon(m);
		float[] p = toScreen(m.position, c);
		float bw = b.getWidth(), bh = b.getHeight();
		return new RectF(p[0] - m.anchorU * bw, p[1] - m.anchorV * bh, p[0] + (1 - m.anchorU) * bw, p[1] + (1 - m.anchorV) * bh);
	}

	private void drawMarkers(Canvas canvas, Camera c) {
		int w = getWidth(), h = getHeight();
		for (MarkerImpl m : markersByZ()) {
			if (!m.visible || m.alpha <= 0)
				continue;
			RectF r = markerRect(m, c);
			if (r.right < 0 || r.bottom < 0 || r.left > w || r.top > h)
				continue;
			markerPaint.setAlpha(Math.round(255 * Math.min(1, m.alpha)));
			Bitmap b = icon(m);
			if (m.rotation != 0) {
				float[] p = toScreen(m.position, c);
				canvas.save();
				canvas.rotate(m.rotation, p[0], p[1]);
				canvas.drawBitmap(b, null, r, markerPaint);
				canvas.restore();
			} else {
				canvas.drawBitmap(b, null, r, markerPaint);
			}
		}
		MarkerImpl info = map.infoWindowMarker;
		if (info != null && info.visible && info.title != null)
			drawInfoWindow(canvas, info, c);
	}

	RectF infoRect;

	private void drawInfoWindow(Canvas canvas, MarkerImpl m, Camera c) {
		RectF mr = markerRect(m, c);
		float ax = mr.left + m.infoU * mr.width(), ay = mr.top + m.infoV * mr.height();
		float pad = 10 * density;
		textPaint.setColor(Color.BLACK);
		textPaint.setTextSize(14 * density);
		textPaint.setFakeBoldText(true);
		float tw = textPaint.measureText(m.title);
		float th = 14 * density;
		float sw = 0;
		if (m.snippet != null) {
			textPaint.setFakeBoldText(false);
			textPaint.setTextSize(13 * density);
			sw = textPaint.measureText(m.snippet);
		}
		float bw = Math.min(getWidth() - 2 * pad, Math.max(tw, sw) + 2 * pad);
		float bh = th + 2 * pad + (m.snippet != null ? 17 * density : 0);
		float arrow = 8 * density;
		RectF r = new RectF(ax - bw / 2, ay - arrow - bh, ax + bw / 2, ay - arrow);
		bubblePaint.setStyle(Paint.Style.FILL);
		bubblePaint.setColor(0x40000000);
		canvas.drawRoundRect(new RectF(r.left, r.top + density, r.right, r.bottom + density), 4 * density, 4 * density, bubblePaint);
		bubblePaint.setColor(Color.WHITE);
		canvas.drawRoundRect(r, 4 * density, 4 * density, bubblePaint);
		Path tip = new Path();
		tip.moveTo(ax - arrow, ay - arrow - 1);
		tip.lineTo(ax + arrow, ay - arrow - 1);
		tip.lineTo(ax, ay);
		tip.close();
		canvas.drawPath(tip, bubblePaint);
		textPaint.setTextSize(14 * density);
		textPaint.setFakeBoldText(true);
		canvas.drawText(m.title, r.left + pad, r.top + pad + th * 0.85f, textPaint);
		if (m.snippet != null) {
			textPaint.setFakeBoldText(false);
			textPaint.setTextSize(13 * density);
			textPaint.setColor(0xff555555);
			canvas.drawText(m.snippet, r.left + pad, r.top + pad + th + 14 * density, textPaint);
		}
		infoRect = r;
	}

	private void drawAttribution(Canvas canvas, int w, int h) {
		String text = "© OpenStreetMap";
		textPaint.setFakeBoldText(false);
		textPaint.setTextSize(10 * density);
		float tw = textPaint.measureText(text);
		float x = w - padRight - tw - 4 * density, y = h - padBottom - 4 * density;
		bubblePaint.setStyle(Paint.Style.FILL);
		bubblePaint.setColor(0xb0ffffff);
		canvas.drawRect(x - 3 * density, y - 11 * density, w - padRight, h - padBottom, bubblePaint);
		textPaint.setColor(0xff333333);
		canvas.drawText(text, x, y - 1 * density, textPaint);
	}

	/* --- tiles --- */

	private static String key(int z, int x, int y) {
		return z + "/" + x + "/" + y;
	}

	private Bitmap tile(int z, int x, int y) {
		final String k = key(z, x, y);
		Bitmap b = tiles.get(k);
		if (b != null)
			return b;
		synchronized (pending) {
			if (pending.contains(k))
				return null;
			Long f = failed.get(k);
			if (f != null && SystemClock.uptimeMillis() - f < 30000)
				return null;
			pending.add(k);
		}
		final int fz = z, fx = x, fy = y;
		loader.execute(new Runnable() {
			@Override
			public void run() {
				final Bitmap t = load(fz, fx, fy);
				handler.post(new Runnable() {
					@Override
					public void run() {
						synchronized (pending) {
							pending.remove(k);
							if (t == null)
								failed.put(k, SystemClock.uptimeMillis());
						}
						if (t != null) {
							tiles.put(k, t);
							invalidate();
						}
					}
				});
			}
		});
		return null;
	}

	private Bitmap load(int z, int x, int y) {
		File f = new File(cacheDir, z + "/" + x + "/" + y + ".png");
		byte[] bytes = null;
		boolean stale = !f.isFile() || System.currentTimeMillis() - f.lastModified() > TILE_MAX_AGE;
		if (stale) {
			bytes = download(z, x, y);
			if (bytes != null) {
				try {
					f.getParentFile().mkdirs();
					FileOutputStream out = new FileOutputStream(f);
					out.write(bytes);
					out.close();
				} catch (Exception e) {
					Log.w(TAG, "tile not cached: " + e);
				}
			}
		}
		if (bytes == null && f.isFile())
			return BitmapFactory.decodeFile(f.getPath());
		return bytes != null ? BitmapFactory.decodeByteArray(bytes, 0, bytes.length) : null;
	}

	private byte[] download(int z, int x, int y) {
		String url = tileUrl.replace("{z}", Integer.toString(z)).replace("{x}", Integer.toString(x)).replace("{y}", Integer.toString(y));
		HttpURLConnection conn = null;
		try {
			conn = (HttpURLConnection) new URL(url).openConnection();
			conn.setRequestProperty("User-Agent", USER_AGENT);
			conn.setConnectTimeout(15000);
			conn.setReadTimeout(20000);
			if (conn.getResponseCode() != 200) {
				Log.w(TAG, "tile " + z + "/" + x + "/" + y + ": HTTP " + conn.getResponseCode());
				return null;
			}
			InputStream in = conn.getInputStream();
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			int r;
			while ((r = in.read(buf)) > 0)
				out.write(buf, 0, r);
			in.close();
			return out.toByteArray();
		} catch (Exception e) {
			Log.w(TAG, "tile " + z + "/" + x + "/" + y + ": " + e);
			return null;
		} finally {
			if (conn != null)
				conn.disconnect();
		}
	}

	/* --- gestures --- */

	private float lastX, lastY, downX, downY;
	private boolean dragging, pinching;
	private long lastTapUp;
	private float lastTapX, lastTapY;
	private boolean doubleTap;
	private float pinchDist, pinchZoom;
	private LatLng pinchAnchor;

	private static float spacing(MotionEvent e) {
		float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1);
		return (float)Math.sqrt(dx * dx + dy * dy);
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		UiSettingsImpl ui = map.ui;
		switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				map.stopAnimation(true);
				lastX = downX = e.getX();
				lastY = downY = e.getY();
				dragging = pinching = false;
				doubleTap = e.getEventTime() - lastTapUp < 300 && Math.hypot(e.getX() - lastTapX, e.getY() - lastTapY) < 40 * density;
				if (getParent() != null)
					getParent().requestDisallowInterceptTouchEvent(true);
				return true;
			case MotionEvent.ACTION_POINTER_DOWN:
				if (e.getPointerCount() >= 2 && ui.get(UiSettingsImpl.ZOOM_GESTURES)) {
					pinching = true;
					pinchDist = Math.max(1, spacing(e));
					pinchZoom = map.camera.zoom;
					float fx = (e.getX(0) + e.getX(1)) / 2, fy = (e.getY(0) + e.getY(1)) / 2;
					pinchAnchor = fromScreen(fx, fy, map.camera);
					map.startMove(GoogleMapImpl.REASON_GESTURE);
				}
				return true;
			case MotionEvent.ACTION_MOVE:
				if (pinching && e.getPointerCount() >= 2) {
					float fx = (e.getX(0) + e.getX(1)) / 2, fy = (e.getY(0) + e.getY(1)) / 2;
					Camera c = map.camera;
					Camera n = new Camera(c.target, map.clampZoom(pinchZoom + (float)(Math.log(Math.max(1, spacing(e)) / pinchDist) / Math.log(2))), c.tilt, c.bearing);
					n.target = ui.get(UiSettingsImpl.SCROLL_GESTURES) ? targetKeeping(pinchAnchor, fx, fy, n) : c.target;
					map.setCamera(n);
					return true;
				}
				if (!dragging && Math.hypot(e.getX() - downX, e.getY() - downY) > 8 * density && ui.get(UiSettingsImpl.SCROLL_GESTURES)) {
					dragging = true;
					map.startMove(GoogleMapImpl.REASON_GESTURE);
				}
				if (dragging) {
					Camera c = map.camera;
					LatLng t = fromScreen(centerX() - (e.getX() - lastX), centerY() - (e.getY() - lastY), c);
					map.setCamera(new Camera(t, c.zoom, c.tilt, c.bearing));
					lastX = e.getX();
					lastY = e.getY();
				}
				return true;
			case MotionEvent.ACTION_POINTER_UP: {
				/* continue dragging with the finger that stays */
				int up = e.getActionIndex();
				int keep = up == 0 ? 1 : 0;
				lastX = e.getX(keep);
				lastY = e.getY(keep);
				if (e.getPointerCount() <= 2)
					pinching = false;
				dragging = true;
				return true;
			}
			case MotionEvent.ACTION_UP:
				if (dragging || pinching) {
					dragging = pinching = false;
					map.endMove();
				} else if (doubleTap && ui.get(UiSettingsImpl.ZOOM_GESTURES)) {
					lastTapUp = 0;
					CameraUpdateFactoryImpl.Update u = new CameraUpdateFactoryImpl.Update();
					u.kind = CameraUpdateFactoryImpl.Update.ZOOM_BY;
					u.zoom = 1;
					u.focus = true;
					u.x = e.getX();
					u.y = e.getY();
					map.animate(u, 250, null, GoogleMapImpl.REASON_GESTURE);
				} else {
					lastTapUp = e.getEventTime();
					lastTapX = e.getX();
					lastTapY = e.getY();
					tap(e.getX(), e.getY());
				}
				return true;
			case MotionEvent.ACTION_CANCEL:
				if (dragging || pinching)
					map.endMove();
				dragging = pinching = false;
				return true;
		}
		return true;
	}

	@Override
	public boolean onGenericMotionEvent(MotionEvent e) {
		if (e.getActionMasked() == MotionEvent.ACTION_SCROLL && map.ui.get(UiSettingsImpl.ZOOM_GESTURES)) {
			float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
			if (v != 0) {
				Camera c = map.camera;
				LatLng at = fromScreen(e.getX(), e.getY(), c);
				Camera n = new Camera(c.target, map.clampZoom(c.zoom + (v > 0 ? 0.5f : -0.5f)), c.tilt, c.bearing);
				n.target = targetKeeping(at, e.getX(), e.getY(), n);
				map.startMove(GoogleMapImpl.REASON_GESTURE);
				map.setCamera(n);
				map.endMove();
				return true;
			}
		}
		return super.onGenericMotionEvent(e);
	}

	private void tap(float x, float y) {
		Camera c = map.camera;
		if (infoRect != null && map.infoWindowMarker != null && infoRect.contains(x, y)) {
			map.infoWindowClicked(map.infoWindowMarker);
			return;
		}
		ArrayList<MarkerImpl> markers = markersByZ();
		float slop = 6 * density;
		for (int i = markers.size() - 1; i >= 0; i--) {
			MarkerImpl m = markers.get(i);
			if (!m.visible)
				continue;
			RectF r = markerRect(m, c);
			r.inset(-slop, -slop);
			if (r.contains(x, y)) {
				map.markerClicked(m);
				return;
			}
		}
		for (ShapeImpl sh : new ArrayList<>(map.shapes)) {
			if (sh.kind == ShapeImpl.CIRCLE && sh.clickable && sh.visible) {
				float[] p = toScreen(sh.center, c);
				float r = (float)(sh.radius / (EARTH_CIRCUMFERENCE * Math.cos(Math.toRadians(sh.center.lat))) * scale(c.zoom));
				if (Math.hypot(x - p[0], y - p[1]) <= r) {
					map.circleClicked(sh);
					return;
				}
			}
		}
		if (map.infoWindowMarker != null)
			map.showInfoWindow(null);
		map.mapClicked(fromScreen(x, y, c));
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		map.sizeChanged();
	}
}
