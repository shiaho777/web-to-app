package main

import (
	"github.com/labstack/echo/v4"
	"os"
	"sync/atomic"
	"time"
)

func main() {
	port := os.Getenv("PORT")
	if port == "" {
		port = "1323"
	}
	start := time.Now()
	var requests, sent atomic.Int64
	e := echo.New()
	e.HideBanner = true
	e.Use(func(next echo.HandlerFunc) echo.HandlerFunc {
		return func(c echo.Context) error {
			requests.Add(1)
			err := next(c)
			sent.Add(c.Response().Size)
			return err
		}
	})
	e.File("/", "sample.html")
	e.GET("/health", func(c echo.Context) error {
		return c.JSON(200, map[string]string{"status": "healthy", "uptime": time.Since(start).String()})
	})
	e.GET("/api/services", func(c echo.Context) error {
		return c.JSON(200, map[string]any{"requests": requests.Load(), "bytes": sent.Load(), "seconds": int(time.Since(start).Seconds()), "status": "healthy"})
	})
	e.Logger.Fatal(e.Start("127.0.0.1:" + port))
}
