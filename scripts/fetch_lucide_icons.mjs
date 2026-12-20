// One-shot asset preparation for the deliberately tiny Lucide subset bundled in :core:designsystem.
// Phase 1 uses icons only for primary navigation and the detail-screen back affordance. Lucide is
// ISC licensed (see licenses/Lucide-ISC.txt). Generated XML stays monochrome for Compose tinting.
import { mkdir, writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const outputDir = path.join(
  root,
  "core",
  "designsystem",
  "src",
  "main",
  "res",
  "drawable",
);

const icons = {
  ic_home: "house",
  ic_measurements: "audio-lines",
  ic_tools: "sliders-horizontal",
  ic_sessions: "folder-open",
  ic_settings: "settings-2",
  ic_arrow_left: "arrow-left",
};

function readAttributes(source) {
  const attributes = {};
  for (const match of source.matchAll(/([A-Za-z_:][\w:.-]*)="([^"]*)"/g)) {
    attributes[match[1]] = match[2];
  }
  return attributes;
}

function circlePath(cx, cy, r) {
  const left = cx - r;
  const right = cx + r;
  return `M${left},${cy} a${r},${r} 0 1,0 ${2 * r},0 a${r},${r} 0 1,0 ${-2 * r},0Z`;
}

function roundedRectPath(x, y, width, height, rx, ry) {
  if (!rx && !ry) {
    return `M${x},${y} h${width} v${height} h${-width}Z`;
  }
  const horizontal = rx || ry;
  const vertical = ry || rx;
  return [
    `M${x + horizontal},${y}`,
    `h${width - 2 * horizontal}`,
    `a${horizontal},${vertical} 0 0,1 ${horizontal},${vertical}`,
    `v${height - 2 * vertical}`,
    `a${horizontal},${vertical} 0 0,1 ${-horizontal},${vertical}`,
    `h${-(width - 2 * horizontal)}`,
    `a${horizontal},${vertical} 0 0,1 ${-horizontal},${-vertical}`,
    `v${-(height - 2 * vertical)}`,
    `a${horizontal},${vertical} 0 0,1 ${horizontal},${-vertical}Z`,
  ].join("");
}

function pointsToPath(points, close) {
  const pairs = points
    .trim()
    .split(/\s+/)
    .map((pair) => pair.split(",").map(Number));
  return pairs
    .map(([x, y], index) => `${index === 0 ? "M" : "L"}${x},${y}`)
    .join(" ") + (close ? "Z" : "");
}

function svgToPathData(svg) {
  const paths = [];
  for (const match of svg.matchAll(/<(path|circle|line|polyline|polygon|rect)\b([^>]*)\/?>/g)) {
    const tag = match[1];
    const attributes = readAttributes(match[2]);
    if (tag === "path") {
      if (attributes.d) paths.push(attributes.d);
    } else if (tag === "circle") {
      paths.push(
        circlePath(
          Number(attributes.cx ?? 0),
          Number(attributes.cy ?? 0),
          Number(attributes.r ?? 0),
        ),
      );
    } else if (tag === "line") {
      paths.push(
        `M${Number(attributes.x1)},${Number(attributes.y1)} L${Number(attributes.x2)},${Number(attributes.y2)}`,
      );
    } else if (tag === "polyline" || tag === "polygon") {
      paths.push(pointsToPath(attributes.points ?? "", tag === "polygon"));
    } else if (tag === "rect") {
      paths.push(
        roundedRectPath(
          Number(attributes.x ?? 0),
          Number(attributes.y ?? 0),
          Number(attributes.width ?? 0),
          Number(attributes.height ?? 0),
          Number(attributes.rx ?? 0),
          Number(attributes.ry ?? attributes.rx ?? 0),
        ),
      );
    }
  }
  return paths;
}

function toVectorDrawable(pathData) {
  const pathElements = pathData
    .map(
      (data) =>
        `    <path\n        android:fillColor="@android:color/transparent"\n        android:strokeColor="#FFFFFFFF"\n        android:strokeWidth="1.8"\n        android:strokeLineCap="round"\n        android:strokeLineJoin="round"\n        android:pathData="${data}" />`,
    )
    .join("\n");
  return [
    '<?xml version="1.0" encoding="utf-8"?>',
    '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
    '    android:width="24dp"',
    '    android:height="24dp"',
    '    android:viewportWidth="24"',
    '    android:viewportHeight="24">',
    pathElements,
    "</vector>",
    "",
  ].join("\n");
}

await mkdir(outputDir, { recursive: true });
for (const [resourceName, lucideName] of Object.entries(icons)) {
  const url = `https://raw.githubusercontent.com/lucide-icons/lucide/main/icons/${lucideName}.svg`;
  const response = await fetch(url);
  if (!response.ok) {
    throw new Error(`Could not download ${lucideName}: HTTP ${response.status}`);
  }
  const svg = await response.text();
  const pathData = svgToPathData(svg);
  if (pathData.length === 0) {
    throw new Error(`No drawable paths found in ${lucideName}`);
  }
  await writeFile(path.join(outputDir, `${resourceName}.xml`), toVectorDrawable(pathData), "utf8");
  process.stdout.write(`.${resourceName} (${lucideName})\n`);
}
process.stdout.write(`Generated ${Object.keys(icons).length} vectors.\n`);
