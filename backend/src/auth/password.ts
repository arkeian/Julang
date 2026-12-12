import crypto from "node:crypto";

const SCRYPT_N = 16384;
const SCRYPT_R = 8;
const SCRYPT_P = 1;
const KEY_LEN = 64;
const DUMMY_SALT = "00112233445566778899aabbccddeeff";

function scryptAsync(password: string, saltHex: string, n: number, r: number, p: number): Promise<Buffer> {
  return new Promise((resolve, reject) => {
    crypto.scrypt(password, Buffer.from(saltHex, "hex"), KEY_LEN, { N: n, r, p, maxmem: 64 * 1024 * 1024 }, (err, key) => {
      if (err) reject(err); else resolve(key);
    });
  });
}

export async function hashPassword(password: string): Promise<string> {
  const saltHex = crypto.randomBytes(16).toString("hex");
  const derived = await scryptAsync(password, saltHex, SCRYPT_N, SCRYPT_R, SCRYPT_P);
  return `scrypt$${SCRYPT_N}$${SCRYPT_R}$${SCRYPT_P}$${saltHex}$${derived.toString("hex")}`;
}

export async function verifyPassword(password: string, encodedHash: string): Promise<boolean> {
  const parts = encodedHash.split("$");
  if (parts.length !== 6 || parts[0] !== "scrypt") return false;
  const [n, r, p] = [Number.parseInt(parts[1], 10), Number.parseInt(parts[2], 10), Number.parseInt(parts[3], 10)];
  const [, , , , saltHex, expectedHex] = parts;
  if (!Number.isInteger(n) || !Number.isInteger(r) || !Number.isInteger(p)) return false;
  if (!/^[a-f0-9]{32}$/.test(saltHex) || !/^[a-f0-9]{128}$/.test(expectedHex)) return false;
  const derived = await scryptAsync(password, saltHex, n, r, p);
  const expected = Buffer.from(expectedHex, "hex");
  return derived.length === expected.length && crypto.timingSafeEqual(derived, expected);
}

/** Equalize login timing when account does not exist. */
export async function constantTimeDummyPasswordCheck(password: string): Promise<void> {
  await scryptAsync(password || "dummy", DUMMY_SALT, SCRYPT_N, SCRYPT_R, SCRYPT_P);
}
