"""Original MEL line icon family, shared SVG and Android vector sources."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / "docs/design/assets"
RES = ROOT / "app/src/main/res/drawable"
ICONS = {
    "camera": "M4,6 L8,6 L10,3 L14,3 L16,6 L20,6 Q22,6 22,8 L22,19 Q22,21 20,21 L4,21 Q2,21 2,19 L2,8 Q2,6 4,6 Z M17,13 A5,5 0 1,1 7,13 A5,5 0 1,1 17,13",
    "remote": "M7,10 L17,10 Q18,10 18,12 L18,22 Q18,23 17,23 L7,23 Q6,23 6,22 L6,12 Q6,10 7,10 Z M3,4 Q12,-3 21,4 M6,7 Q12,2 18,7 M12,20 L12,20.1",
    "back": "M20,12 L4,12 M10,5 L3,12 L10,19",
    "info": "M22,12 A10,10 0 1,1 2,12 A10,10 0 1,1 22,12 M12,10 L12,17 M12,6.7 L12,6.8",
    "refresh": "M20,7 A9,9 0 1,0 21,15 M20,2 L20,8 L14,8",
    "wifi": "M2,8 Q12,-1 22,8 M5,12 Q12,6 19,12 M8,16 Q12,12 16,16 M12,20 L12,20.2",
    "power": "M12,2 L12,12 M6,5 A9,9 0 1,0 18,5",
    "chevron": "M9,5 L16,12 L9,19",
    "manual": "M9,2 L15,2 L15,8 L9,8 Z M12,8 L12,12 M4,17 L4,12 L20,12 L20,17 M1,17 L7,17 L7,22 L1,22 Z M17,17 L23,17 L23,22 L17,22 Z",
    "flash_on": "M13,2 L4,14 L11,14 L10,22 L20,9 L13,9 Z",
    "flash_off": "M13,2 L9,8 M7,11 L4,14 L11,14 L10,22 L16,15 M17,9 L13,9 M3,3 L21,21",
    "timer": "M9,2 L15,2 M12,7 L12,13 M20,6 L22,4 M21,14 A9,9 0 1,1 3,14 A9,9 0 1,1 21,14",
    "switch_camera": "M20,7 A9,9 0 0,0 4,8 M20,2 L20,8 L14,8 M4,17 A9,9 0 0,0 20,16 M4,22 L4,16 L10,16",
    "photo_library": "M4,3 L20,3 Q22,3 22,5 L22,19 Q22,21 20,21 L4,21 Q2,21 2,19 L2,5 Q2,3 4,3 Z M3,18 L9,11 L13,15 L17,9 L22,16 M8,7 A1.5,1.5 0 1,1 5,7 A1.5,1.5 0 1,1 8,7",
    "sort": "M3,5 L21,5 M3,11 L15,11 M3,17 L9,17",
    "warning": "M22,12 A10,10 0 1,1 2,12 A10,10 0 1,1 22,12 M12,6 L12,13 M12,17 L12,17.1",
}
for name, path in ICONS.items():
    (ART / f"icon_{name}.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="{path}" fill="none" stroke="#8ef2d4" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>')
    (RES / f"mel_icon_{name}.xml").write_text(
        f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="@android:color/transparent" android:strokeColor="#8EF2D4" android:strokeWidth="1.6" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="{path}"/></vector>')
