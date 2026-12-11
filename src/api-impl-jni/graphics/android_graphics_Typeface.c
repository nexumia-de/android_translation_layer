#include <fontconfig/fontconfig.h>
#include <fontconfig/fcfreetype.h>
#include <pango/pangofc-fontmap.h>
#include <pango/pangocairo.h>

#include "../defines.h"
#include "../util.h"

#include "../generated_headers/android_graphics_Typeface.h"

static gboolean font_map_config_changed(gpointer user_data)
{
	pango_fc_font_map_config_changed(PANGO_FC_FONT_MAP(pango_cairo_font_map_get_default()));
	return G_SOURCE_REMOVE;
}

JNIEXPORT jstring JNICALL Java_android_graphics_Typeface_nativeAddFontFile(JNIEnv *env, jclass class, jstring path_jstr, jboolean on_main_thread, jintArray weight_and_italic)
{
	const char *path = (*env)->GetStringUTFChars(env, path_jstr, NULL);
	jstring family_jstr = NULL;
	int count = 0;
	FcPattern *pattern = FcFreeTypeQuery((const FcChar8 *)path, 0, NULL, &count);
	FcChar8 *family = NULL;
	if (pattern && FcPatternGetString(pattern, FC_FAMILY, 0, &family) == FcResultMatch &&
	    FcConfigAppFontAddFile(FcConfigGetCurrent(), (const FcChar8 *)path)) {
		family_jstr = (*env)->NewStringUTF(env, (const char *)family);
		/* a variable font has a weight range: its default instance is drawn, keep 400 */
		int fc_weight, fc_slant;
		jint values[2] = {400, 0};
		if (FcPatternGetInteger(pattern, FC_WEIGHT, 0, &fc_weight) == FcResultMatch)
			values[0] = FcWeightToOpenType(fc_weight);
		if (FcPatternGetInteger(pattern, FC_SLANT, 0, &fc_slant) == FcResultMatch)
			values[1] = fc_slant != FC_SLANT_ROMAN;
		(*env)->SetIntArrayRegion(env, weight_and_italic, 0, 2, values);
		atl_pango_fonts_changed(); // the font maps of the other threads
		if (on_main_thread)
			font_map_config_changed(NULL);
		else // the font map belongs to the main thread
			g_idle_add(font_map_config_changed, NULL);
	} else {
		printf("Typeface: can't read %s\n", path);
	}
	if (pattern)
		FcPatternDestroy(pattern);
	(*env)->ReleaseStringUTFChars(env, path_jstr, path);
	return family_jstr;
}
