// Turns whatever photo the member picked into a small square JPEG before it is uploaded.
//
// Why in the browser and on the server both:
// - The browser can decode far more than the server: WebP, AVIF, and on Safari HEIC (iPhone
//   photos). Java's ImageIO reads only JPEG and PNG. Re-encoding here means any photo the browser
//   can show is accepted, and the server only ever receives a JPEG.
// - A 6 MB phone photo becomes ~80 KB, so the upload is quick on mobile data, and the server's
//   2 MB limit is never near.
// The server still checks and re-encodes everything it receives: client code can be bypassed by
// anyone sending requests by hand, so it is a convenience, never the security boundary.

export const OUTPUT_SIZE = 512
// Bigger than any real photo; this only stops the tab decoding something absurd.
export const MAX_INPUT_BYTES = 25 * 1024 * 1024

export class AvatarImageError extends Error {}

export async function prepareAvatar(file: File): Promise<Blob> {
  if (!file.type.startsWith("image/")) throw new AvatarImageError("That file isn't an image. Choose a JPEG, PNG or WebP photo.")
  if (file.size > MAX_INPUT_BYTES) throw new AvatarImageError("That photo is over 25 MB. Choose a smaller one.")

  let bitmap: ImageBitmap
  try {
    // imageOrientation "from-image" applies the EXIF rotation, so a portrait phone photo isn't
    // uploaded sideways (the re-encode drops the EXIF tag that told viewers to rotate it).
    bitmap = await createImageBitmap(file, { imageOrientation: "from-image" })
  } catch {
    throw new AvatarImageError("This browser can't read that image. Try a JPEG or PNG.")
  }

  // Center crop to a square, scaled down to 512 (never up).
  const side = Math.min(bitmap.width, bitmap.height)
  const out = Math.min(side, OUTPUT_SIZE)
  const canvas = document.createElement("canvas")
  canvas.width = out
  canvas.height = out
  const ctx = canvas.getContext("2d")
  if (!ctx) throw new AvatarImageError("This browser can't prepare the image.")
  // JPEG has no transparency: paint white first so transparent PNG areas don't turn black.
  ctx.fillStyle = "#fff"
  ctx.fillRect(0, 0, out, out)
  ctx.imageSmoothingQuality = "high"
  ctx.drawImage(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side, 0, 0, out, out)
  bitmap.close()

  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/jpeg", 0.9))
  if (!blob) throw new AvatarImageError("This browser can't prepare the image.")
  return blob
}
