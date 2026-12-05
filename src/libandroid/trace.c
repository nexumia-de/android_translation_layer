#include <stdbool.h>
#include <stdint.h>

/* NDK android/trace.h: there is no atrace on Linux, so tracing is never enabled
 * and the section calls are no-ops (React Native's libworklets links them) */

bool ATrace_isEnabled()
{
	return false;
}

void ATrace_beginSection(const char *section_name)
{
}

void ATrace_endSection(void)
{
}

void ATrace_beginAsyncSection(const char *section_name, int32_t cookie)
{
}

void ATrace_endAsyncSection(const char *section_name, int32_t cookie)
{
}

void ATrace_setCounter(const char *counter_name, int64_t counter_value)
{
}
