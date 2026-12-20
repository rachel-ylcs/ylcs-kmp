"""Group Dokka sidebar entries without changing their destinations."""

import json
import sys
from pathlib import Path

from bs4 import BeautifulSoup


NAMESPACE = "love.yinlin"


def toc_parts(part):
    return part.find_all("div", class_="toc--part", recursive=False)


def toc_row(part):
    return part.find("div", class_="toc--row", recursive=False)


def add_toggle(soup, part, label):
    row = toc_row(part)
    if row.find("button", class_="toc--button"):
        return
    button = soup.new_tag("button", attrs={
        "class": "toc--button",
        "type": "button",
        "aria-expanded": "false",
        "aria-label": label,
        "onclick": f"window.handleTocButtonClick(event, {json.dumps(part['id'])})",
    })
    row.insert(0, button)


def group_parts(soup, parent, entries, edition):
    nodes = {(): parent}
    for segments, part in sorted(entries, key=lambda entry: (len(entry[0]), entry[0])):
        for depth in range(1, len(segments)):
            prefix = segments[:depth]
            if prefix in nodes:
                continue
            group_id = f"{parent.get('id', edition)}--group--{'.'.join(prefix)}"
            group = soup.new_tag("div", id=group_id, attrs={"class": "toc--part"})
            row = soup.new_tag("div", attrs={"class": "toc--row"})
            label = soup.new_tag("span")
            label.string = prefix[-1]
            row.append(label)
            group.append(row)
            nodes[prefix[:-1]].append(group)
            nodes[prefix] = group
            add_toggle(soup, group, ".".join(prefix))

        container = nodes[segments[:-1]]
        link = toc_row(part).find("a", class_="toc--link")
        link["aria-label"] = link.get_text(strip=True)
        link.string = segments[-1]
        container.append(part)
        nodes[segments] = part
        if container is not parent:
            add_toggle(soup, container, ".".join(segments[:-1]))


def set_nesting(part, depth):
    for child in toc_parts(part):
        child["data-nesting-level"] = str(depth)
        set_nesting(child, depth + 1)


def prepare_sidebar(root, edition):
    path = root / "navigation.html"
    soup = BeautifulSoup(path.read_text(encoding="utf-8"), "html.parser")
    menu = soup.find("div", class_="sideMenu")
    if menu is None:
        raise ValueError(f"No Dokka sidebar found in {path}")
    if menu.has_attr("data-rachel-navigation"):
        return
    modules = []
    for module in toc_parts(menu):
        name = module["pageid"].split("::", 1)[0]
        if not name.startswith(f"{NAMESPACE}."):
            module.decompose()
            continue
        module_segments = tuple(name.removeprefix(f"{NAMESPACE}.").split("."))
        packages = []
        for package in toc_parts(module):
            link = toc_row(package).find("a", class_="toc--link")
            package_name = link.get_text(strip=True)
            if package_name == name:
                segments = module_segments[-1]
            elif package_name.startswith(f"{name}."):
                segments = package_name.removeprefix(f"{name}.")
            else:
                segments = package_name.removeprefix(f"{NAMESPACE}.")
            packages.append((tuple(segments.split(".")), package.extract()))
        group_parts(soup, module, packages, edition)
        modules.append((module_segments, module.extract()))
    if not modules:
        raise ValueError(f"No Rachel modules found in {path}")
    group_parts(soup, menu, modules, edition)
    set_nesting(menu, 0)
    menu["data-rachel-navigation"] = ""
    path.write_text(str(soup), encoding="utf-8")


if __name__ == "__main__":
    general = Path(sys.argv[1])
    harmony = general / "harmony"
    prepare_sidebar(general, "general")
    prepare_sidebar(harmony, "openharmony")
