// The few functions Godot's ANGLE build leaves to the program that links it (Godot brings its own). ASTC textures:
// every iPhone GPU decodes them itself, so ANGLE's software decoder is only reported unavailable. Thread names: pthread.
#include <pthread.h>
enum astcenc_profile : int {}; enum astcenc_error : int {};
struct astcenc_config; struct astcenc_context; struct astcenc_image; struct astcenc_swizzle;
static const astcenc_error NOT_HERE = (astcenc_error)1;
astcenc_error astcenc_config_init(astcenc_profile, unsigned, unsigned, unsigned, float, unsigned, astcenc_config *) { return NOT_HERE; }
astcenc_error astcenc_context_alloc(const astcenc_config *, unsigned, astcenc_context **c) { if (c) *c = nullptr; return NOT_HERE; }
astcenc_error astcenc_decompress_image(astcenc_context *, const unsigned char *, unsigned long, astcenc_image *, const astcenc_swizzle *, unsigned) { return NOT_HERE; }
astcenc_error astcenc_decompress_reset(astcenc_context *) { return NOT_HERE; }
void astcenc_context_free(astcenc_context *) {}
const char *astcenc_get_error_string(astcenc_error) { return "ASTC software decoding is not built in"; }
namespace angle { void SetCurrentThreadName(const char *name) { if (name) pthread_setname_np(name); } }
