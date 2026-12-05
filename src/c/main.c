#include <stdio.h>

int main(void) {
#ifdef _WIN32
    printf("Hello from Windows (.exe built on Linux)!\n");
#else
    printf("Hello from Linux!\n");
#endif
    return 0;
}
