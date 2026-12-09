package ai.verdant.image;

/**
 * Imagen validada y normalizada: redimensionada y recodificada a JPEG, sin
 * metadatos EXIF (se eliminan ubicación GPS y datos del dispositivo).
 */
public record PreparedImage(int slot, String role, byte[] jpegBytes, int width, int height) {
    public String mimeType() {
        return "image/jpeg";
    }
}
