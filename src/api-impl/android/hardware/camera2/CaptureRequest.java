/*
 * Copyright (C) 2013 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/*
 * The public constants and keys of AOSP's class of the same name (frameworks/base,
 * commit 99460bd2555a50499d22306a9e22052904819a0e, LineageOS lineage-21.0:
 * Android 14). The rest is ATL's.
 */

package android.hardware.camera2;

import android.view.Surface;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class CaptureRequest extends CameraMetadata<CaptureRequest.Key<?>> {

	public static final class Key<T> {
		private final String name;

		Key(String name) {
			this.name = name;
		}

		public Key(String name, Class<T> type) {
			this.name = name;
		}

		public String getName() {
			return name;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Key && ((Key<?>)other).name.equals(name);
		}

		@Override
		public int hashCode() {
			return name.hashCode();
		}

		@Override
		public String toString() {
			return "CaptureRequest.Key(" + name + ")";
		}
	}

	private final Set<Surface> targets = new LinkedHashSet<>();
	private Object tag;

	CaptureRequest() {}

	@SuppressWarnings("unchecked")
	public <T> T get(Key<T> key) {
		return (T)atlValues.get(key);
	}

	public Object getTag() {
		return tag;
	}

	public boolean isReprocess() {
		return false;
	}

	/** ATL: the surfaces to fill */
	public Set<Surface> atlTargets() {
		return targets;
	}

	/* what a request changes in ATL; other keys are kept and returned with the result */
	static List<Key<?>> atlSupportedKeys() {
		return Arrays.<Key<?>>asList(CONTROL_MODE, CONTROL_CAPTURE_INTENT, CONTROL_AE_MODE, CONTROL_AF_MODE, CONTROL_AWB_MODE,
		                             CONTROL_AE_TARGET_FPS_RANGE, JPEG_ORIENTATION, JPEG_QUALITY);
	}

	public static final class Builder {
		private final CaptureRequest request = new CaptureRequest();

		/** ATL: CameraDevice.createCaptureRequest() */
		public Builder() {}

		public <T> void set(Key<T> key, T value) {
			request.atlValues.put(key, value);
		}

		@SuppressWarnings("unchecked")
		public <T> T get(Key<T> key) {
			return (T)request.atlValues.get(key);
		}

		public void addTarget(Surface outputTarget) {
			request.targets.add(outputTarget);
		}

		public void removeTarget(Surface outputTarget) {
			request.targets.remove(outputTarget);
		}

		public void setTag(Object tag) {
			request.tag = tag;
		}

		public CaptureRequest build() {
			CaptureRequest built = new CaptureRequest();
			built.atlValues.putAll(request.atlValues);
			built.targets.addAll(request.targets);
			built.tag = request.tag;
			return built;
		}
	}

	public static final Key<Integer> COLOR_CORRECTION_MODE = new Key<>("android.colorCorrection.mode");
	public static final Key<android.hardware.camera2.params.ColorSpaceTransform> COLOR_CORRECTION_TRANSFORM = new Key<>("android.colorCorrection.transform");
	public static final Key<android.hardware.camera2.params.RggbChannelVector> COLOR_CORRECTION_GAINS = new Key<>("android.colorCorrection.gains");
	public static final Key<Integer> COLOR_CORRECTION_ABERRATION_MODE = new Key<>("android.colorCorrection.aberrationMode");
	public static final Key<Integer> CONTROL_AE_ANTIBANDING_MODE = new Key<>("android.control.aeAntibandingMode");
	public static final Key<Integer> CONTROL_AE_EXPOSURE_COMPENSATION = new Key<>("android.control.aeExposureCompensation");
	public static final Key<Boolean> CONTROL_AE_LOCK = new Key<>("android.control.aeLock");
	public static final Key<Integer> CONTROL_AE_MODE = new Key<>("android.control.aeMode");
	public static final Key<android.hardware.camera2.params.MeteringRectangle[]> CONTROL_AE_REGIONS = new Key<>("android.control.aeRegions");
	public static final Key<android.util.Range<Integer>> CONTROL_AE_TARGET_FPS_RANGE = new Key<>("android.control.aeTargetFpsRange");
	public static final Key<Integer> CONTROL_AE_PRECAPTURE_TRIGGER = new Key<>("android.control.aePrecaptureTrigger");
	public static final Key<Integer> CONTROL_AF_MODE = new Key<>("android.control.afMode");
	public static final Key<android.hardware.camera2.params.MeteringRectangle[]> CONTROL_AF_REGIONS = new Key<>("android.control.afRegions");
	public static final Key<Integer> CONTROL_AF_TRIGGER = new Key<>("android.control.afTrigger");
	public static final Key<Boolean> CONTROL_AWB_LOCK = new Key<>("android.control.awbLock");
	public static final Key<Integer> CONTROL_AWB_MODE = new Key<>("android.control.awbMode");
	public static final Key<android.hardware.camera2.params.MeteringRectangle[]> CONTROL_AWB_REGIONS = new Key<>("android.control.awbRegions");
	public static final Key<Integer> CONTROL_CAPTURE_INTENT = new Key<>("android.control.captureIntent");
	public static final Key<Integer> CONTROL_EFFECT_MODE = new Key<>("android.control.effectMode");
	public static final Key<Integer> CONTROL_MODE = new Key<>("android.control.mode");
	public static final Key<Integer> CONTROL_SCENE_MODE = new Key<>("android.control.sceneMode");
	public static final Key<Integer> CONTROL_VIDEO_STABILIZATION_MODE = new Key<>("android.control.videoStabilizationMode");
	public static final Key<Integer> CONTROL_POST_RAW_SENSITIVITY_BOOST = new Key<>("android.control.postRawSensitivityBoost");
	public static final Key<Boolean> CONTROL_ENABLE_ZSL = new Key<>("android.control.enableZsl");
	public static final Key<Integer> CONTROL_EXTENDED_SCENE_MODE = new Key<>("android.control.extendedSceneMode");
	public static final Key<Float> CONTROL_ZOOM_RATIO = new Key<>("android.control.zoomRatio");
	public static final Key<Integer> CONTROL_SETTINGS_OVERRIDE = new Key<>("android.control.settingsOverride");
	public static final Key<Integer> CONTROL_AUTOFRAMING = new Key<>("android.control.autoframing");
	public static final Key<Integer> EDGE_MODE = new Key<>("android.edge.mode");
	public static final Key<Integer> FLASH_MODE = new Key<>("android.flash.mode");
	public static final Key<Integer> FLASH_STRENGTH_LEVEL = new Key<>("android.flash.strengthLevel");
	public static final Key<Integer> HOT_PIXEL_MODE = new Key<>("android.hotPixel.mode");
	public static final Key<android.location.Location> JPEG_GPS_LOCATION = new Key<>("android.jpeg.gpsLocation");
	public static final Key<Integer> JPEG_ORIENTATION = new Key<>("android.jpeg.orientation");
	public static final Key<Byte> JPEG_QUALITY = new Key<>("android.jpeg.quality");
	public static final Key<Byte> JPEG_THUMBNAIL_QUALITY = new Key<>("android.jpeg.thumbnailQuality");
	public static final Key<android.util.Size> JPEG_THUMBNAIL_SIZE = new Key<>("android.jpeg.thumbnailSize");
	public static final Key<Float> LENS_APERTURE = new Key<>("android.lens.aperture");
	public static final Key<Float> LENS_FILTER_DENSITY = new Key<>("android.lens.filterDensity");
	public static final Key<Float> LENS_FOCAL_LENGTH = new Key<>("android.lens.focalLength");
	public static final Key<Float> LENS_FOCUS_DISTANCE = new Key<>("android.lens.focusDistance");
	public static final Key<Integer> LENS_OPTICAL_STABILIZATION_MODE = new Key<>("android.lens.opticalStabilizationMode");
	public static final Key<Integer> NOISE_REDUCTION_MODE = new Key<>("android.noiseReduction.mode");
	public static final Key<android.graphics.Rect> SCALER_CROP_REGION = new Key<>("android.scaler.cropRegion");
	public static final Key<Integer> SCALER_ROTATE_AND_CROP = new Key<>("android.scaler.rotateAndCrop");
	public static final Key<Long> SENSOR_EXPOSURE_TIME = new Key<>("android.sensor.exposureTime");
	public static final Key<Long> SENSOR_FRAME_DURATION = new Key<>("android.sensor.frameDuration");
	public static final Key<Integer> SENSOR_SENSITIVITY = new Key<>("android.sensor.sensitivity");
	public static final Key<int[]> SENSOR_TEST_PATTERN_DATA = new Key<>("android.sensor.testPatternData");
	public static final Key<Integer> SENSOR_TEST_PATTERN_MODE = new Key<>("android.sensor.testPatternMode");
	public static final Key<Integer> SENSOR_PIXEL_MODE = new Key<>("android.sensor.pixelMode");
	public static final Key<Integer> SHADING_MODE = new Key<>("android.shading.mode");
	public static final Key<Integer> STATISTICS_FACE_DETECT_MODE = new Key<>("android.statistics.faceDetectMode");
	public static final Key<Boolean> STATISTICS_HOT_PIXEL_MAP_MODE = new Key<>("android.statistics.hotPixelMapMode");
	public static final Key<Integer> STATISTICS_LENS_SHADING_MAP_MODE = new Key<>("android.statistics.lensShadingMapMode");
	public static final Key<Integer> STATISTICS_OIS_DATA_MODE = new Key<>("android.statistics.oisDataMode");
	public static final Key<android.hardware.camera2.params.TonemapCurve> TONEMAP_CURVE = new Key<>("android.tonemap.curve");
	public static final Key<Integer> TONEMAP_MODE = new Key<>("android.tonemap.mode");
	public static final Key<Float> TONEMAP_GAMMA = new Key<>("android.tonemap.gamma");
	public static final Key<Integer> TONEMAP_PRESET_CURVE = new Key<>("android.tonemap.presetCurve");
	public static final Key<Boolean> BLACK_LEVEL_LOCK = new Key<>("android.blackLevel.lock");
	public static final Key<Float> REPROCESS_EFFECTIVE_EXPOSURE_FACTOR = new Key<>("android.reprocess.effectiveExposureFactor");
	public static final Key<Integer> DISTORTION_CORRECTION_MODE = new Key<>("android.distortionCorrection.mode");
	public static final Key<Integer> EXTENSION_STRENGTH = new Key<>("android.extension.strength");
}
