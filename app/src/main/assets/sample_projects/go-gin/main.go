package main

import (
	"github.com/gin-gonic/gin"
	"log"
	"os"
	"strconv"
	"time"
)

type Item struct {
	ID    int    `json:"id"`
	Name  string `json:"name"`
	Price int    `json:"price"`
	Stock int    `json:"stock"`
}

func main() {
	port := os.Getenv("PORT")
	if port == "" {
		port = "8080"
	}
	gin.SetMode(gin.ReleaseMode)
	router := gin.Default()
	started := time.Now()
	items := []Item{{1, "X100 VI", 1599, 3}, {2, "GR III", 969, 7}, {3, "X-T5", 1699, 0}, {4, "Z fc", 959, 2}, {5, "EOS R50", 679, 8}}
	router.StaticFile("/", "sample.html")
	api := router.Group("/api")
	api.GET("/items", func(c *gin.Context) {
		c.JSON(200, gin.H{"status": "ok", "data": items, "count": len(items)})
	})
	api.GET("/items/:id", func(c *gin.Context) {
		id, err := strconv.Atoi(c.Param("id"))
		if err == nil {
			for _, item := range items {
				if item.ID == id {
					c.JSON(200, gin.H{"status": "ok", "data": item})
					return
				}
			}
		}
		c.JSON(404, gin.H{"status": "missing"})
	})
	api.GET("/health", func(c *gin.Context) { c.JSON(200, gin.H{"status": "healthy", "uptime": time.Since(started).String()}) })
	if err := router.Run("127.0.0.1:" + port); err != nil {
		log.Fatal(err)
	}
}
