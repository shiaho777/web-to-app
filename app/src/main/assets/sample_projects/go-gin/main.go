package main

import (
	"archive/zip"
	"bytes"
	"errors"
	"io"
	"log"
	"net/http"
	"os"
	"sort"
	"time"

	"github.com/gin-gonic/gin"
)

type Entry struct {
	Name   string `json:"name"`
	Size   uint64 `json:"size"`
	Packed uint64 `json:"packed"`
}

func inspect(c *gin.Context) {
	if c.ContentType() != "application/octet-stream" {
		c.Status(http.StatusUnsupportedMediaType)
		return
	}
	body, err := io.ReadAll(http.MaxBytesReader(c.Writer, c.Request.Body, 64<<20))
	if err != nil {
		c.Status(http.StatusRequestEntityTooLarge)
		return
	}
	archive, err := zip.NewReader(bytes.NewReader(body), int64(len(body)))
	if err != nil && !errors.Is(err, zip.ErrInsecurePath) {
		c.Status(http.StatusBadRequest)
		return
	}
	if len(archive.File) > 50000 {
		c.Status(http.StatusRequestEntityTooLarge)
		return
	}
	files := []Entry{}
	var total uint64
	for _, f := range archive.File {
		if f.FileInfo().IsDir() {
			continue
		}
		if f.UncompressedSize64 > (1<<53)-1-total || f.CompressedSize64 > uint64(len(body)) {
			c.Status(http.StatusBadRequest)
			return
		}
		total += f.UncompressedSize64
		files = append(files, Entry{f.Name, f.UncompressedSize64, f.CompressedSize64})
	}
	sort.SliceStable(files, func(i, j int) bool { return files[i].Packed > files[j].Packed })
	c.JSON(http.StatusOK, gin.H{"bytes": len(body), "total": total, "files": files})
}

func main() {
	port := os.Getenv("PORT")
	if port == "" {
		port = "8080"
	}
	gin.SetMode(gin.ReleaseMode)
	router := gin.Default()
	started := time.Now()
	router.StaticFile("/", "sample.html")
	router.POST("/api/inspect", inspect)
	router.GET("/health", func(c *gin.Context) { c.JSON(200, gin.H{"status": "healthy", "uptime": time.Since(started).String()}) })
	if err := router.Run("127.0.0.1:" + port); err != nil {
		log.Fatal(err)
	}
}
