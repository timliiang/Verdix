package io.github.timliiang.user.avatar;

import io.github.timliiang.common.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.UUID;
import java.util.regex.Pattern;

// Profile pictures on local disk, under <app.uploads.dir>/avatars, served by AvatarWebConfig at
// /api/uploads/avatars/<file>.
//
// The upload is never saved as sent. It is decoded and re-encoded as a fresh JPEG:
// - Proof it is an image. The first bytes must be a JPEG or PNG signature AND the image must decode.
//   The client's Content-Type and file name are ignored; both are whatever the client says.
// - No hidden payload. A file can be a valid image and, say, HTML at the same time (a "polyglot").
//   Re-encoding keeps only the pixels, so nothing else survives.
// - Privacy. Phone photos carry EXIF metadata, often the GPS spot where they were taken. Re-encoding
//   drops all metadata.
// - Size. Center-cropped to a square, at most 512px: every avatar is small and the same shape.
//
// Files are named by a random UUID, never by anything the client sent, so a name can't climb out of
// the folder ("../../x") or overwrite someone else's, and nobody can guess other members' URLs.
// A new name per upload also means a URL's content never changes, so browsers may cache it forever.
@Component
public class AvatarStorage {

    public static final String URL_PREFIX = "/api/uploads/avatars/";
    static final int OUTPUT_SIZE = 512;
    // Decoding allocates width x height x 4 bytes before anything else; a tiny file can claim to be
    // 50000 x 50000 (a "decompression bomb", ~10 GB). The header is read first and checked.
    static final int MAX_SOURCE_DIMENSION = 6000;
    private static final Pattern OWN_FILE = Pattern.compile("[0-9a-f-]{36}\\.jpg");

    private final Path directory;

    public AvatarStorage(@Value("${app.uploads.dir:uploads}") String uploadsDir) {
        this.directory = directoryFor(uploadsDir);
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not create avatar folder " + directory, e);
        }
    }

    // Static so AvatarWebConfig can find the folder without needing this bean: @WebMvcTest slices
    // load every WebMvcConfigurer but not plain @Components, and would fail to start otherwise.
    static Path directoryFor(String uploadsDir) {
        return Paths.get(uploadsDir, "avatars").toAbsolutePath().normalize();
    }

    // Validates, re-encodes and saves the upload. Returns its public URL path.
    public String store(MultipartFile file) {
        if (file.isEmpty()) throw new BadRequestException("Choose an image to upload.");
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!isJpeg(bytes) && !isPng(bytes))
            throw new BadRequestException("That file isn't a JPEG or PNG image.");

        BufferedImage square = squareCrop(decode(bytes));
        String filename = UUID.randomUUID() + ".jpg";
        Path target = directory.resolve(filename);
        // Written to a temp file first, then moved into place in one step: a request reading the
        // folder never sees a half-written image.
        try {
            Path temp = Files.createTempFile(directory, "upload-", ".tmp");
            try {
                writeJpeg(square, temp);
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save avatar", e);
        }
        return URL_PREFIX + filename;
    }

    // Deletes a stored avatar given its URL. Ignores anything that isn't one of ours (null, an old
    // external URL), so callers can pass whatever imageUrl held. Best effort: a file that can't be
    // deleted is only wasted disk, never a reason to fail the member's request.
    public void deleteByUrl(String url) {
        if (url == null || !url.startsWith(URL_PREFIX)) return;
        String name = url.substring(URL_PREFIX.length());
        if (!OWN_FILE.matcher(name).matches()) return;
        try {
            Files.deleteIfExists(directory.resolve(name));
        } catch (IOException ignored) {
            // Left behind; harmless.
        }
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        if (b.length < sig.length) return false;
        for (int i = 0; i < sig.length; i++) if (b[i] != sig[i]) return false;
        return true;
    }

    private static BufferedImage decode(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new BadRequestException("That image couldn't be read.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                // Header only: no pixels decoded yet.
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w > MAX_SOURCE_DIMENSION || h > MAX_SOURCE_DIMENSION)
                    throw new BadRequestException("That image is too large. Use one under 6000 pixels on each side.");
                if (w < 1 || h < 1) throw new BadRequestException("That image couldn't be read.");
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new BadRequestException("That image couldn't be read.");
        }
    }

    // Center crop to a square, then scale down to OUTPUT_SIZE (never up: a small image stays small
    // rather than being blown up into blur). Painted onto an opaque RGB canvas over white, because
    // JPEG has no transparency and a PNG's transparent pixels would otherwise turn black.
    private static BufferedImage squareCrop(BufferedImage src) {
        int side = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - side) / 2;
        int y = (src.getHeight() - side) / 2;
        int out = Math.min(side, OUTPUT_SIZE);

        BufferedImage dst = new BufferedImage(out, out, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, out, out);
            g.drawImage(src, 0, 0, out, out, x, y, x + side, y + side, null);
        } finally {
            g.dispose();
        }
        return dst;
    }

    private static void writeJpeg(BufferedImage image, Path target) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(0.88f);
        try (ImageOutputStream out = ImageIO.createImageOutputStream(target.toFile())) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
    }
}
