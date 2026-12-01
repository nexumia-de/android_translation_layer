/* NDK ASharedMemory (android/sharedmem.h, API 26): a region is a file descriptor that can be
 * mapped and passed to other processes; on Linux that is a memfd. */

#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <stddef.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

int ASharedMemory_create(const char *name, size_t size)
{
	if (size == 0)
		return -EINVAL;
	int fd = memfd_create(name ? name : "ashmem", MFD_CLOEXEC | MFD_ALLOW_SEALING);
	if (fd < 0)
		return -errno;
	if (ftruncate(fd, size) < 0) {
		int err = errno;
		close(fd);
		return -err;
	}
	return fd;
}

size_t ASharedMemory_getSize(int fd)
{
	struct stat st;
	if (fstat(fd, &st) < 0)
		return 0;
	return st.st_size;
}

/* Android can only remove protection bits; sealing writes is the closest a memfd offers */
int ASharedMemory_setProt(int fd, int prot)
{
	if (prot & ~(PROT_READ | PROT_WRITE | PROT_EXEC))
		return -EINVAL;
	if (!(prot & PROT_WRITE) && fcntl(fd, F_ADD_SEALS, F_SEAL_FUTURE_WRITE) < 0)
		return -errno;
	return 0;
}
