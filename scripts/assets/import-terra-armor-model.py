"""Mirror the authored bracer if requested, then export geometry and exact embedded texture."""
import argparse
import base64
import copy
import json
from pathlib import Path
import shutil
from uuid import uuid4

ROOT = Path(__file__).resolve().parents[2]
MODEL = ROOT / "artwork/terra-armor/terra-armor-prototype.bbmodel"
ASSETS = ROOT / "src/main/resources/assets/jeecore"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--mirror-left", action="store_true")
    parser.add_argument("--mirror-left-shin", action="store_true")
    args = parser.parse_args()
    model = json.loads(MODEL.read_text())
    groups = {g["uuid"]: g for g in model.get("groups", [])}
    nodes = {}
    def visit(node):
        if isinstance(node, str):
            return
        group = groups.get(node.get("uuid"), node)
        nodes[group["name"]] = (group, node)
        for child in node.get("children", []):
            visit(child)
    for node in model["outliner"]:
        visit(node)
    elements = {e["uuid"]: e for e in model["elements"]}
    mirror_parts = (["bracer"] if args.mirror_left else []) + (["shin"] if args.mirror_left_shin else [])
    for part in mirror_parts:
        backup = MODEL.parent / "backups" / f"terra-armor-before-{part}-mirror.bbmodel"
        if not backup.exists():
            backup.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(MODEL, backup)
        source, source_node = nodes[f"left_{part}"]
        target, target_node = nodes[f"right_{part}"]
        old_ids = set(target_node["children"])
        model["elements"] = [e for e in model["elements"] if e["uuid"] not in old_ids]
        target_node["children"] = []
        target["origin"] = [-source["origin"][0], *source["origin"][1:]]
        target["rotation"] = [source.get("rotation", [0, 0, 0])[0],
                              -source.get("rotation", [0, 0, 0])[1], -source.get("rotation", [0, 0, 0])[2]]
        for element_id in source_node["children"]:
            element = copy.deepcopy(elements[element_id])
            element["uuid"] = str(uuid4())
            element["name"] = element["name"].replace(f"left_{part}", f"right_{part}")
            element["from"][0], element["to"][0] = -element["to"][0], -element["from"][0]
            if "origin" in element:
                element["origin"][0] *= -1
            if "rotation" in element:
                element["rotation"][1] *= -1
                element["rotation"][2] *= -1
            faces = {}
            for name, face in element["faces"].items():
                name = {"east": "west", "west": "east"}.get(name, name)
                face["uv"][0], face["uv"][2] = face["uv"][2], face["uv"][0]
                face["rotation"] = -face.get("rotation", 0) % 360
                faces[name] = face
            element["faces"] = faces
            model["elements"].append(element)
            target_node["children"].append(element["uuid"])
        elements = {e["uuid"]: e for e in model["elements"]}
        print(f"Mirrored {len(target_node['children'])} left-{part} cuboids to the right; original backed up.")
    # Keep authored materials separate, preserving their image bytes and per-face UVs.
    texture_outputs = []
    texture_specs = []
    for index, entry in enumerate(model["textures"]):
        source = entry["source"]
        assert source.startswith("data:image/png;base64,"), "Embed textures in Blockbench before importing."
        filename = "terra-armor.png" if index == 0 else f"terra-armor_{index}.png"
        resource = "jeecore:textures/entity/terragolem/" + filename
        path = ASSETS / "textures/entity/terragolem" / filename
        texture_outputs.append((path, base64.b64decode(source.split(",", 1)[1])))
        texture_specs.append({"material": resource,
                              "texture_width": entry.get("uv_width", model["resolution"]["width"]),
                              "texture_height": entry.get("uv_height", model["resolution"]["height"])})
    texture = model["textures"][0]
    output = {"texture": "jeecore:textures/entity/terragolem/terra-armor.png",
              "texture_width": texture.get("uv_width", model["resolution"]["width"]),
              "texture_height": texture.get("uv_height", model["resolution"]["height"]), "groups": []}
    bone_names = ["right_leg", "left_leg", "right_arm", "left_arm", "head"]
    for index, name in enumerate(["right_shin", "left_shin", "right_bracer", "left_bracer", "mask"]):
        group, node = nodes[name]
        bone = nodes[bone_names[index]][0]
        assert not any(group.get("rotation", [0, 0, 0])) and not any(bone.get("rotation", [0, 0, 0])), "Bake group rotations before importing."
        origin = group["origin"]
        offset = [origin[0]-bone["origin"][0], bone["origin"][1]-origin[1], origin[2]-bone["origin"][2]]
        boxes = []
        for element_id in node["children"]:
            element = elements[element_id]
            if element.get("visibility", True) is False or element.get("export", True) is False:
                continue
            assert element.get("type", "cube") == "cube" and not any(element.get("rotation", [0, 0, 0])), "Bake cube rotations before importing."
            low, high = element["from"], element["to"]
            inflate = element.get("inflate", 0)
            faces = copy.deepcopy(element["faces"])
            for face in faces.values():
                reference = face.get("texture")
                if reference is None:
                    continue
                if str(reference).isdigit():
                    texture_index = int(reference)
                else:
                    texture_index = next(i for i, t in enumerate(model["textures"]) if t["uuid"] == reference)
                face.update(texture_specs[texture_index])
            boxes.append({"name": element["name"],
                          "from": [low[0]-origin[0]-inflate, origin[1]-high[1]-inflate, low[2]-origin[2]-inflate],
                          "to": [high[0]-origin[0]+inflate, origin[1]-low[1]+inflate, high[2]-origin[2]+inflate],
                          "faces": faces})
        output["groups"].append({"name": name, "offset": offset, "boxes": boxes})
    destination = ASSETS / "models/entity/terra-armor.json"
    if mirror_parts:
        MODEL.write_text(json.dumps(model, indent=2))
    for texture_path, texture_bytes in texture_outputs:
        texture_path.parent.mkdir(parents=True, exist_ok=True)
        texture_path.write_bytes(texture_bytes)
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(json.dumps(output, indent=2))
    print(f"Exported {[len(g['boxes']) for g in output['groups']]} cuboids per guard with authored face UVs and texture.")


if __name__ == "__main__":
    main()
