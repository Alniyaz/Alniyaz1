#include <stdio.h>

int main(void) {
#ifdef _WIN32
    printf("Hello from Pixel Pluse OS app (Windows .exe)!\n");
#else
    printf("Hello from Pixel Pluse OS app (Linux)!\n");
#endif
    return 0;
}
