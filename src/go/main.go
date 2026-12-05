package main

import (
	"fmt"
	"runtime"
)

func main() {
	fmt.Printf("Pixel Pluse OS app: this program was built for %s/%s\n", runtime.GOOS, runtime.GOARCH)
}
