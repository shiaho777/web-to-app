package main

import (
	"github.com/gofiber/fiber/v2"
	"log"
	"os"
	"runtime"
	"time"
)

func main() {
	started := time.Now()
	port := os.Getenv("PORT")
	if port == "" {
		port = "3000"
	}
	app := fiber.New(fiber.Config{DisableStartupMessage: true})
	app.Get("/", func(c *fiber.Ctx) error { return c.SendFile("sample.html") })
	app.Get("/api/users", func(c *fiber.Ctx) error {
		return c.JSON([]fiber.Map{{"id": 1, "name": "Aya", "role": "Admin"}, {"id": 2, "name": "Lin", "role": "Editor"}})
	})
	app.Get("/api/health", func(c *fiber.Ctx) error {
		var mem runtime.MemStats
		runtime.ReadMemStats(&mem)
		return c.JSON(fiber.Map{"status": "healthy", "framework": "Fiber", "memory_mb": float64(mem.Alloc/1024) / 1024, "gc": mem.NumGC, "seconds": int(time.Since(started).Seconds()), "goroutines": runtime.NumGoroutine()})
	})
	log.Fatal(app.Listen("127.0.0.1:" + port))
}
