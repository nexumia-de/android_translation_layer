package android.hardware.camera2;

import android.atl.ATLPaths;
import android.graphics.Rect;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.util.Range;
import android.util.Rational;
import android.util.Size;
import android.util.SizeF;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/* The cameras of the host and their characteristics (docs/camera.md) */
public final class AtlCameras {
	static final class Camera {
		String id;
		String serial;
		String name;
		int facing;
		int orientation;
		Size largest;
		CameraCharacteristics characteristics;
	}

	/* what apps are offered, as far as the camera reaches */
	private static final int[][] COMMON_SIZES = {
		{4160, 3120}, {4000, 3000}, {3264, 2448}, {2592, 1944}, {2048, 1536}, {1920, 1440}, {1920, 1080}, {1600, 1200},
		{1280, 960}, {1280, 720}, {1024, 768}, {800, 600}, {720, 480}, {640, 480}, {352, 288}, {320, 240}, {176, 144},
	};
	private static final Size UNKNOWN_LARGEST = new Size(1920, 1080);
	private static final long CACHE_NS = 2000000000L;

	private static List<Camera> cameras = Collections.emptyList();
	private static long enumeratedAt;
	private static boolean enumeratedGranted;

	private static final boolean UGLY = System.getenv("ATL_UGLY_ENABLE_CAMERA") != null;
	/* in a sandbox the user grants the camera through the portal */
	static final boolean PORTAL = !UGLY && (ATLPaths.in_flatpak || System.getenv("ATL_CAMERA_PORTAL") != null);
	private static boolean granted;
	private static long grantCheckedAt;

	/* what is listed before the grant, as on Android, where the list needs no permission: the
	 * real cameras are only visible after it, so this guesses a phone's two */
	private static final String[] GUESSED = {
		"", "", "Built-in Back Camera", "back", "", "0", "0",
		"", "", "Built-in Front Camera", "front", "", "0", "0",
	};

	private AtlCameras() {}

	/* whether the app may use the camera: the portal's grant, or, as for location and
	 * microphone, ATL_UGLY_ENABLE_CAMERA outside a sandbox */
	public static boolean permitted() {
		return UGLY || (PORTAL && portalGranted());
	}

	private static synchronized boolean portalGranted() {
		if (grantCheckedAt == 0 || System.nanoTime() - grantCheckedAt >= CACHE_NS) {
			try {
				granted = AtlCameraNative.nativePortalGranted();
			} catch (UnsatisfiedLinkError e) {
				System.err.println("ATL: no camera support: " + e.getMessage());
				granted = false;
			}
			grantCheckedAt = System.nanoTime();
		}
		return granted;
	}

	/* whether requestPermissions can get this permission by asking the portal */
	public static boolean askable(String permission) {
		return PORTAL && "android.permission.CAMERA".equals(permission);
	}

	/* asks the user and waits for the answer; not on the main thread */
	public static void request() {
		if (permitted())
			return;
		AtlCameraNative.nativePortalRequest();
		synchronized (AtlCameras.class) {
			grantCheckedAt = 0;
		}
	}

	public static boolean any() {
		return !list().isEmpty();
	}

	static synchronized List<Camera> list() {
		boolean permitted = permitted();
		if (!permitted && !PORTAL)
			return Collections.emptyList();
		if (enumeratedAt != 0 && enumeratedGranted == permitted && System.nanoTime() - enumeratedAt < CACHE_NS)
			return cameras;
		try {
			if (permitted)
				cameras = describe(AtlCameraNative.nativeEnumerate(PORTAL));
			else
				cameras = describe(AtlCameraNative.nativePortalPresent() ? GUESSED : null);
		} catch (UnsatisfiedLinkError e) {
			System.err.println("ATL: no camera support: " + e.getMessage());
			cameras = Collections.emptyList();
		}
		enumeratedAt = System.nanoTime();
		enumeratedGranted = permitted;
		return cameras;
	}

	static Camera find(String id) {
		for (Camera camera : list()) {
			if (camera.id.equals(id))
				return camera;
		}
		throw new IllegalArgumentException("no camera with id " + id);
	}

	/* PackageManager's android.hardware.camera* features */
	public static boolean hasFeature(String feature) {
		for (Camera camera : list()) {
			switch (feature) {
				case "android.hardware.camera.any":
					return true;
				case "android.hardware.camera":
					if (camera.facing == CameraMetadata.LENS_FACING_BACK)
						return true;
					break;
				case "android.hardware.camera.front":
					if (camera.facing == CameraMetadata.LENS_FACING_FRONT)
						return true;
					break;
				case "android.hardware.camera.external":
					if (camera.facing == CameraMetadata.LENS_FACING_EXTERNAL)
						return true;
					break;
				default:
					return false;
			}
		}
		return false;
	}

	private static List<Camera> describe(String[] fields) {
		List<Camera> found = new ArrayList<>();
		if (fields == null)
			return found;
		for (int i = 0; i + AtlCameraNative.FIELDS <= fields.length; i += AtlCameraNative.FIELDS) {
			Camera camera = new Camera();
			camera.serial = fields[i];
			camera.name = fields[i + 1];
			camera.facing = facing(fields[i + 3], fields[i + 2]);
			camera.orientation = orientation(fields[i + 4], camera.facing);
			int width = number(fields[i + 5]);
			int height = number(fields[i + 6]);
			camera.largest = width > 0 && height > 0 ? new Size(width, height) : UNKNOWN_LARGEST;
			found.add(camera);
		}
		/* "0" is the back camera and "1" the front one, as on phones */
		Collections.sort(found, new Comparator<Camera>() {
			@Override
			public int compare(Camera a, Camera b) {
				return rank(a.facing) - rank(b.facing);
			}
		});
		for (int i = 0; i < found.size(); i++) {
			Camera camera = found.get(i);
			camera.id = Integer.toString(i);
			camera.characteristics = characteristics(camera);
			System.out.println("ATL: camera " + camera.id + ": " + (camera.name.isEmpty() ? "guessed until granted" : camera.name) + ", facing " + camera.facing
			                   + ", orientation " + camera.orientation + ", up to " + camera.largest);
		}
		return Collections.unmodifiableList(found);
	}

	private static int rank(int facing) {
		return facing == CameraMetadata.LENS_FACING_BACK ? 0 : facing == CameraMetadata.LENS_FACING_FRONT ? 1 : 2;
	}

	private static int number(String text) {
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/* api.libcamera.location, else the description WirePlumber gives ("Built-in Front Camera") */
	private static int facing(String location, String description) {
		String text = (location.isEmpty() ? description : location).toLowerCase(Locale.ROOT);
		if (text.contains("front"))
			return CameraMetadata.LENS_FACING_FRONT;
		if (text.contains("back"))
			return CameraMetadata.LENS_FACING_BACK;
		return CameraMetadata.LENS_FACING_EXTERNAL;
	}

	/* libcamera's Rotation counts the other way, see its Android HAL */
	private static int orientation(String rotation, int facing) {
		int degrees = number(rotation);
		if (degrees >= 0)
			return (360 - degrees) % 360;
		if (facing == CameraMetadata.LENS_FACING_BACK)
			return 90;
		return facing == CameraMetadata.LENS_FACING_FRONT ? 270 : 0;
	}

	private static Size[] sizes(Size largest) {
		List<Size> sizes = new ArrayList<>();
		sizes.add(largest);
		for (int[] size : COMMON_SIZES) {
			if (size[0] <= largest.getWidth() && size[1] <= largest.getHeight()
			    && (size[0] != largest.getWidth() || size[1] != largest.getHeight()))
				sizes.add(new Size(size[0], size[1]));
		}
		return sizes.toArray(new Size[0]);
	}

	@SuppressWarnings("unchecked")
	private static CameraCharacteristics characteristics(Camera camera) {
		int width = camera.largest.getWidth();
		int height = camera.largest.getHeight();
		int level = camera.facing == CameraMetadata.LENS_FACING_EXTERNAL
		                ? CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL
		                : CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED;
		Range<Integer>[] fps = (Range<Integer>[])new Range<?>[] {new Range<>(15, 30), new Range<>(30, 30)};
		CameraCharacteristics.AtlBuilder builder = new CameraCharacteristics.AtlBuilder();
		builder.set(CameraCharacteristics.LENS_FACING, camera.facing);
		builder.set(CameraCharacteristics.SENSOR_ORIENTATION, camera.orientation);
		builder.set(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL, level);
		builder.set(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES,
		            new int[] {CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE});
		builder.set(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP, new StreamConfigurationMap(sizes(camera.largest)));
		builder.set(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM, 1.0f);
		builder.set(CameraCharacteristics.SCALER_CROPPING_TYPE, CameraMetadata.SCALER_CROPPING_TYPE_CENTER_ONLY);
		builder.set(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE, new Rect(0, 0, width, height));
		builder.set(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE, new Rect(0, 0, width, height));
		builder.set(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE, camera.largest);
		/* not known: a usual phone sensor, for apps that compute a field of view */
		builder.set(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE, new SizeF(5.6f, 5.6f * height / width));
		builder.set(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS, new float[] {4.0f});
		builder.set(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES, new float[] {2.0f});
		builder.set(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE, 0.0f);
		builder.set(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION, new int[] {0});
		builder.set(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE, CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_UNKNOWN);
		builder.set(CameraCharacteristics.CONTROL_AVAILABLE_MODES, new int[] {CameraMetadata.CONTROL_MODE_AUTO});
		builder.set(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES, new int[] {CameraMetadata.CONTROL_SCENE_MODE_DISABLED});
		builder.set(CameraCharacteristics.CONTROL_AVAILABLE_EFFECTS, new int[] {CameraMetadata.CONTROL_EFFECT_MODE_OFF});
		builder.set(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES, new int[] {0});
		builder.set(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES, new int[] {CameraMetadata.CONTROL_AE_MODE_ON});
		builder.set(CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES, new int[] {CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_AUTO});
		builder.set(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES, fps);
		builder.set(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE, new Range<>(0, 0));
		builder.set(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP, new Rational(1, 6));
		builder.set(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES, new int[] {CameraMetadata.CONTROL_AF_MODE_OFF});
		builder.set(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES, new int[] {CameraMetadata.CONTROL_AWB_MODE_AUTO});
		builder.set(CameraCharacteristics.CONTROL_MAX_REGIONS_AE, 0);
		builder.set(CameraCharacteristics.CONTROL_MAX_REGIONS_AF, 0);
		builder.set(CameraCharacteristics.CONTROL_MAX_REGIONS_AWB, 0);
		builder.set(CameraCharacteristics.FLASH_INFO_AVAILABLE, false);
		builder.set(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES, new int[] {0});
		builder.set(CameraCharacteristics.STATISTICS_INFO_MAX_FACE_COUNT, 0);
		builder.set(CameraCharacteristics.JPEG_AVAILABLE_THUMBNAIL_SIZES, new Size[] {new Size(0, 0)});
		builder.set(CameraCharacteristics.REQUEST_MAX_NUM_OUTPUT_RAW, 0);
		builder.set(CameraCharacteristics.REQUEST_MAX_NUM_OUTPUT_PROC, 3);
		builder.set(CameraCharacteristics.REQUEST_MAX_NUM_OUTPUT_PROC_STALLING, 1);
		builder.set(CameraCharacteristics.REQUEST_PIPELINE_MAX_DEPTH, (byte)4);
		builder.set(CameraCharacteristics.REQUEST_PARTIAL_RESULT_COUNT, 1);
		builder.set(CameraCharacteristics.SYNC_MAX_LATENCY, CameraMetadata.SYNC_MAX_LATENCY_UNKNOWN);
		return builder.build();
	}
}
