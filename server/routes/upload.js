import { Router } from 'express';
import multer from 'multer';
import path from 'path';
import { access, unlink, rename } from 'fs/promises';
import { config } from '../config.js';
import { isSafeFilename } from '../lib/validate.js';

const router = Router();

const storage = multer.diskStorage({
  destination: (req, file, cb) => cb(null, config.videosDir),
  // Use a temp name so we never overwrite existing files mid-stream.
  // The route handler renames to the unique final name after the upload completes.
  filename: (req, file, cb) => {
    const ext = path.extname(file.originalname);
    cb(null, `.tmp-${Date.now()}-${Math.random().toString(36).slice(2)}${ext}`);
  },
});

const upload = multer({
  storage,
  limits: { fileSize: config.maxUploadMb * 1024 * 1024 },
  fileFilter: (req, file, cb) => {
    if (!isSafeFilename(file.originalname)) {
      return cb(Object.assign(new Error('Invalid file'), { code: 'INVALID_EXT' }));
    }
    cb(null, true);
  },
});

async function uniqueName(dir, name) {
  const ext = path.extname(name);
  const base = path.basename(name, ext);
  let candidate = name;
  let i = 1;
  while (true) {
    try {
      await access(path.join(dir, candidate));
      candidate = `${base}-${i}${ext}`;
      i++;
    } catch {
      return candidate;
    }
  }
}

/**
 * POST /api/videos
 *
 * Accepts a multipart upload in the field `video` and saves it to VIDEOS_DIR.
 * Never overwrites an existing file — adds a numeric suffix instead.
 *
 * 201 { filename } on success.
 * 400 if no file, wrong extension, or unsafe name.
 * 413 if the file exceeds MAX_UPLOAD_MB.
 */
router.post('/api/videos', (req, res) => {
  upload.single('video')(req, res, async (err) => {
    if (err) {
      if (err.code === 'LIMIT_FILE_SIZE') {
        return res.status(413).json({ error: 'File too large' });
      }
      if (err.code === 'INVALID_EXT') {
        return res.status(400).json({ error: 'Invalid file type' });
      }
      return res.status(400).json({ error: err.message });
    }

    if (!req.file) {
      return res.status(400).json({ error: 'No file uploaded' });
    }

    const originalName = req.file.originalname;
    const uploadedPath = req.file.path;

    try {
      const finalName = await uniqueName(config.videosDir, originalName);
      const finalPath = path.join(config.videosDir, finalName);
      await rename(uploadedPath, finalPath);
      return res.status(201).json({ filename: finalName });
    } catch (moveErr) {
      await unlink(uploadedPath).catch(() => {});
      return res.status(500).json({ error: 'Failed to save file' });
    }
  });
});

export default router;
