from PIL import Image, ImageDraw
import json, os, zipfile

ROOT = "resource-pack"
ASSET = os.path.join(ROOT, "assets", "requiemscene", "textures", "font")
FONT = os.path.join(ROOT, "assets", "requiemscene", "font")
os.makedirs(ASSET, exist_ok=True)
os.makedirs(FONT, exist_ok=True)

# A title glyph is rendered at 4x scale by Minecraft. This canvas therefore
# produces a 1024x448 HUD surface, large enough for common widescreen/mobile
# viewports without using a world-space display entity.
W, H = 256, 112
NORMAL_BAR = 10

def save(name, draw_fn):
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(im)
    draw_fn(draw)
    im.save(os.path.join(ASSET, name + ".png"))

def bars(thickness, alpha=255):
    def draw(d):
        if thickness > 0:
            d.rectangle((0, 0, W - 1, min(H // 2, thickness) - 1), fill=(0, 0, 0, alpha))
            d.rectangle((0, max(H // 2, H - thickness), W - 1, H - 1), fill=(0, 0, 0, alpha))
    return draw

# Thin, symmetric, full-width letterbox.
save("overlay", bars(NORMAL_BAR))

# Two slow eyelid-like blinks. The middle frame fully closes the entire surface.
blink_thickness = [14, 35, 56, 35, 14, 35, 56, NORMAL_BAR]
for i, thickness in enumerate(blink_thickness):
    save(f"blink_{i}", bars(thickness))

# Fade to black in eight stable full-surface opacity steps.
for i in range(8):
    alpha = round(255 * (i + 1) / 8)
    save(f"fade_{i}", lambda d, a=alpha: d.rectangle((0, 0, W - 1, H - 1), fill=(0, 0, 0, a)))

providers = []
providers.append({"type": "bitmap", "file": "requiemscene:font/overlay.png", "ascent": H // 2, "height": H, "chars": [chr(0xE000)]})
for i in range(8):
    providers.append({"type": "bitmap", "file": f"requiemscene:font/blink_{i}.png", "ascent": H // 2, "height": H, "chars": [chr(0xE001 + i)]})
for i in range(8):
    providers.append({"type": "bitmap", "file": f"requiemscene:font/fade_{i}.png", "ascent": H // 2, "height": H, "chars": [chr(0xE009 + i)]})
with open(os.path.join(FONT, "overlay.json"), "w", encoding="utf-8") as f:
    json.dump({"providers": providers}, f, ensure_ascii=False, indent=2)

os.makedirs(ROOT, exist_ok=True)
with open(os.path.join(ROOT, "pack.mcmeta"), "w", encoding="utf-8") as f:
    json.dump({"pack": {"min_format": 75, "max_format": 75, "description": "RequiemScene Cinematic HUD Overlay"}}, f, indent=2)

os.makedirs("dist", exist_ok=True)
with zipfile.ZipFile("dist/RequiemScene-ResourcePack.zip", "w", zipfile.ZIP_DEFLATED) as z:
    for base, _, files in os.walk(ROOT):
        for file in files:
            path = os.path.join(base, file)
            z.write(path, os.path.relpath(path, ROOT))
print("Generated dist/RequiemScene-ResourcePack.zip")
