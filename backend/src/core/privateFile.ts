import { closeSync, existsSync, lstatSync, mkdirSync, openSync } from 'node:fs';
import { dirname, isAbsolute } from 'node:path';

/** Prepare service-owned storage without following symlinks or opening shared private data. */
export function ensurePrivateFile(path: string): void {
  if (!isAbsolute(path)) throw new Error('Private storage path must be absolute');
  mkdirSync(dirname(path), { recursive: true, mode: 0o700 });
  const parent = lstatSync(dirname(path));
  if (!parent.isDirectory() || parent.isSymbolicLink() || (parent.mode & 0o022) !== 0 ||
      (process.getuid && parent.uid !== process.getuid()))
    throw new Error('Private storage parent must be an owned directory without shared write access or symlink');
  if (!existsSync(path)) {
    // O_EXCL prevents following a racing symlink. Existing files must already be private.
    try { const fd = openSync(path, 'wx', 0o600); closeSync(fd); }
    catch (error) { if ((error as NodeJS.ErrnoException).code !== 'EEXIST') throw error; }
  }
  const file = lstatSync(path);
  if (!file.isFile() || file.isSymbolicLink()) throw new Error('Private storage must be a regular file, never a symlink');
  if ((file.mode & 0o077) !== 0 || (process.getuid && file.uid !== process.getuid()))
    throw new Error('Private storage must be owned by the service user with private permissions');
}
