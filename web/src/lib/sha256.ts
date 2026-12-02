/**
 * SHA-256。
 *
 * 只用于两件事：校验导入的库与 manifest 记录一致、判断"这份备份换没换"。
 * 不做安全用途，所以 `crypto.subtle` 不可用（非安全上下文）时返回空串，
 * 调用方跳过比对即可，不能因此拒绝打开备份。
 */
export async function sha256Hex(bytes: Uint8Array): Promise<string> {
  const subtle = globalThis.crypto?.subtle;
  if (!subtle) return "";

  const digest = await subtle.digest("SHA-256", bytes as unknown as BufferSource);
  return Array.from(new Uint8Array(digest))
    .map((byte) => byte.toString(16).padStart(2, "0"))
    .join("");
}
