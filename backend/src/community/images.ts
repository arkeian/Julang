import sharp from 'sharp';
import { AppError } from '../core/errors';
import { sanitizePng } from '../places/png';

const MAX_BYTES = 2 * 1024 * 1024;
let activeTransforms = 0;

/** Decode before storing; never preserve EXIF, GPS, comments, profiles or trailing payloads. */
export async function sanitizeCommunityImage(mime: string, bytes: Buffer): Promise<Buffer> {
  if (!Buffer.isBuffer(bytes) || bytes.length === 0 || bytes.length > MAX_BYTES)
    throw new AppError(413, 'VALIDATION_ERROR', 'Ukuran gambar maksimal 2 MB');
  if (mime === 'image/png') return sanitizePng(bytes, mime).image;
  if (mime !== 'image/jpeg' || bytes.length < 3 || !bytes.subarray(0, 3).equals(Buffer.from([255, 216, 255])))
    throw new AppError(400, 'VALIDATION_ERROR', 'Hanya gambar PNG atau JPEG yang didukung');
  if (activeTransforms >= 4)
    throw new AppError(429, 'RATE_LIMITED', 'Pemrosesan gambar sedang penuh. Coba lagi.', { retryAfterSec: 1 });
  activeTransforms++;
  try {
    const image = sharp(bytes, { failOn: 'warning', limitInputPixels: 2048 * 2048, sequentialRead: true });
    const metadata = await image.metadata();
    if (metadata.format !== 'jpeg' || !metadata.width || !metadata.height ||
        metadata.width > 2048 || metadata.height > 2048 || (metadata.pages ?? 1) !== 1)
      throw new Error('Unsupported dimensions or format');
    const clean = await image.autoOrient().jpeg({ quality: 84 }).timeout({ seconds: 3 }).toBuffer();
    if (clean.length > MAX_BYTES) throw new AppError(413, 'VALIDATION_ERROR', 'Hasil gambar melebihi 2 MB');
    return clean;
  } catch (error) {
    if (error instanceof AppError) throw error;
    throw new AppError(400, 'VALIDATION_ERROR', 'JPEG rusak atau terlalu besar. Pilih gambar maksimal 2048 piksel per sisi');
  } finally { activeTransforms--; }
}
