"""Re-encode uploaded pixels in a bounded, isolated process."""
import resource
import sys
import warnings

from PIL import Image, ImageOps

Image.MAX_IMAGE_PIXELS = 24_000_000
warnings.simplefilter("error", Image.DecompressionBombWarning)


def sanitize(source, destination):
    with Image.open(source, formats=["JPEG", "PNG", "GIF", "WEBP", "AVIF"]) as image:
        if image.width * image.height > Image.MAX_IMAGE_PIXELS:
            raise ValueError("image too large")
        frames, delays = [], []
        loop = image.info.get("loop", 0)
        for index in range(101):
            try:
                image.seek(index)
            except EOFError:
                break
            if index == 100 or (index + 1) * image.width * image.height > 32_000_000:
                raise ValueError("animation too large")
            pixels = ImageOps.exif_transpose(image)
            if pixels.mode not in ("RGB", "RGBA") or "transparency" in pixels.info:
                pixels = pixels.convert("RGBA")
            pixels.info.clear()
            frames.append(pixels)
            delays.append(image.info.get("duration", 100))
        options = dict(save_all=True, append_images=frames[1:], duration=delays, loop=loop) if len(frames) > 1 else {}
        if len(frames) == 1:
            options["method"] = 0
        frames[0].save(destination, "WEBP", quality=90, **options)


if __name__ == "__main__":
    resource.setrlimit(resource.RLIMIT_CPU, (25, 25))
    resource.setrlimit(resource.RLIMIT_FSIZE, (50 << 20, 50 << 20))
    if sys.platform == "linux":
        resource.setrlimit(resource.RLIMIT_AS, (768 << 20, 768 << 20))
    sanitize(*sys.argv[1:])
