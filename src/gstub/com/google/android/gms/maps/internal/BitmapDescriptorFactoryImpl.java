package com.google.android.gms.maps.internal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Parcel;
import java.io.InputStream;

/* IBitmapDescriptorFactoryDelegate: marker icons, resolved when first drawn. */
public class BitmapDescriptorFactoryImpl extends MapsBinder {
	BitmapDescriptorFactoryImpl() {
		super(M + "IBitmapDescriptorFactoryDelegate");
	}

	static final class Descriptor {
		int resource;
		String asset, file, path;
		Bitmap bitmap;
		float hue = Float.NaN;
		boolean loaded;

		Bitmap get(Context context, float density) {
			if (loaded)
				return bitmap;
			loaded = true;
			try {
				if (bitmap != null) {
				} else if (resource != 0) {
					bitmap = BitmapFactory.decodeResource(context.getResources(), resource);
				} else if (asset != null) {
					InputStream in = context.getAssets().open(asset);
					bitmap = BitmapFactory.decodeStream(in);
					in.close();
				} else if (file != null) {
					bitmap = BitmapFactory.decodeStream(context.openFileInput(file));
				} else if (path != null) {
					bitmap = BitmapFactory.decodeFile(path);
				}
			} catch (Exception e) {
				android.util.Log.w(TAG, "marker icon not loaded", e);
			}
			if (bitmap == null)
				bitmap = defaultMarker(Float.isNaN(hue) ? 0 : hue, density);
			return bitmap;
		}
	}

	/** Google's default marker: a pin in the given hue (0 = red). */
	static Bitmap defaultMarker(float hue, float density) {
		int w = Math.round(27 * density), h = Math.round(43 * density);
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
		fill.setColor(Color.HSVToColor(new float[] {hue, 0.85f, 0.92f}));
		Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
		stroke.setStyle(Paint.Style.STROKE);
		stroke.setStrokeWidth(density);
		stroke.setColor(Color.HSVToColor(new float[] {hue, 0.9f, 0.55f}));
		float r = w / 2f - density;
		Path pin = new Path();
		pin.addArc(new RectF(w / 2f - r, density, w / 2f + r, density + 2 * r), 150, 240);
		pin.lineTo(w / 2f, h - density);
		pin.close();
		c.drawPath(pin, fill);
		c.drawPath(pin, stroke);
		Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
		dot.setColor(Color.HSVToColor(new float[] {hue, 0.9f, 0.45f}));
		c.drawCircle(w / 2f, density + r, r / 3, dot);
		return b;
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		Descriptor d = new Descriptor();
		switch (code) {
			case 1:
				d.resource = data.readInt();
				break;
			case 2:
				d.asset = data.readString();
				break;
			case 3:
				d.file = data.readString();
				break;
			case 4: /* defaultMarker */
				break;
			case 5:
				d.hue = data.readFloat();
				break;
			case 6:
				if (data.readInt() != 0)
					d.bitmap = Bitmap.CREATOR.createFromParcel(data);
				break;
			case 7:
				d.path = data.readString();
				break;
			default:
				return false;
		}
		okBinder(reply, ObjectWrapper.wrap(d));
		return true;
	}
}
