import os
from PIL import Image

source_image_path = r"C:/Users/prasa/AndroidStudioProjects/KrishnaGoldShop/app/src/main/ic_launcher-playstore.png"
res_dir = r"C:/Users/prasa/AndroidStudioProjects/KrishnaGoldShop/app/src/main/res"

sizes = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192
}

source_img = Image.open(source_image_path).convert("RGBA")

for folder, size in sizes.items():
    target_dir = os.path.join(res_dir, folder)
    os.makedirs(target_dir, exist_ok=True)

    # 1. Full icon for legacy ic_launcher and ic_launcher_round
    full_icon = source_img.resize((size, size), Image.Resampling.LANCZOS)
    full_icon.save(os.path.join(target_dir, "ic_launcher.png"), "PNG")
    full_icon.save(os.path.join(target_dir, "ic_launcher_round.png"), "PNG")

    # 2. Padded foreground for adaptive icon (safe zone: 72% of total size, centered)
    fg_size = int(size * 0.72)
    fg_img = source_img.resize((fg_size, fg_size), Image.Resampling.LANCZOS)

    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    offset = (size - fg_size) // 2
    canvas.paste(fg_img, (offset, offset), fg_img)
    canvas.save(os.path.join(target_dir, "ic_launcher_foreground.png"), "PNG")

print("Successfully regenerated icons with adaptive safe zone padding!")
