package main

import (
	"fmt"
	"runtime"
)

func main() {
	fmt.Printf("Hello! This program was built for %s/%s\n", runtime.GOOS, runtime.GOARCH)
}
