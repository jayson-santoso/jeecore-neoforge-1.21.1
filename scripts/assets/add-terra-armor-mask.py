"""Add the editable full-face shell mask without replacing existing authored guards."""
import copy
import json
from pathlib import Path
import shutil
from uuid import uuid4

ROOT = Path(__file__).resolve().parents[2]
path = ROOT / "artwork/terra-armor/terra-armor-prototype.bbmodel"
model = json.loads(path.read_text())
if any(g.get("name") == "mask" for g in model.get("groups", [])):
    raise SystemExit("The authored mask already exists; existing edits are preserved.")
backup = path.parent / "backups/terra-armor-before-mask.bbmodel"
backup.parent.mkdir(parents=True, exist_ok=True)
if not backup.exists():
    shutil.copy2(path, backup)
template = model["groups"][0]
head = copy.deepcopy(template)
head.update(name="head", uuid=str(uuid4()), origin=[0, 24, 0], rotation=[0, 0, 0], children=[])
mask = copy.deepcopy(template)
mask.update(name="mask", uuid=str(uuid4()), origin=[0, 28.2, -4.9], rotation=[0, 0, 0], children=[])
model["groups"].extend([head, mask])
children = []
boxes = [
    ("face", [-4.65, 24, -5.2], [4.65, 32.2, -4.55]),
    ("brow", [-4.9, 31.2, -5.35], [4.9, 32.5, -4.1]),
    ("left_temple", [4.35, 24.2, -4.9], [4.95, 31.3, -1]),
    ("right_temple", [-4.95, 24.2, -4.9], [-4.35, 31.3, -1]),
    ("nose_ridge", [-.8, 26.2, -5.6], [.8, 30.2, -5.15]),
    ("jaw", [-4.2, 23.9, -5.3], [4.2, 25.5, -4.2]),
]
for name, low, high in boxes:
    key = str(uuid4())
    model["elements"].append({"name": "mask_"+name, "uuid": key, "type": "cube",
                              "from": low, "to": high, "origin": mask["origin"],
                              "faces": {face: {"uv": [0, 0, 8, 8], "texture": 0}
                                        for face in ["north", "south", "east", "west", "up", "down"]}})
    children.append(key)
model["outliner"].append({"uuid": head["uuid"], "isOpen": True,
                          "children": [{"uuid": mask["uuid"], "isOpen": True, "children": children}]})
for animation in model.get("animations", []):
    if animation.get("name") != "shell.assemble":
        continue
    animation["length"] = 1.7
    animation.setdefault("animators", {})[mask["uuid"]] = {
        "name": "mask", "type": "bone", "keyframes": [
            {"channel": "scale", "time": time, "interpolation": "linear", "uuid": str(uuid4()),
             "data_points": [{"x": str(scale), "y": str(scale), "z": str(scale)}]}
            for time, scale in [(0, 0), (1, 0), (1.3, .65), (1.55, 1.14), (1.7, 1)]
        ]}
path.write_text(json.dumps(model, indent=2))
print("Added an editable six-cuboid full-face mask; authored bracers/shins are preserved.")
