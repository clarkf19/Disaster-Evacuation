"""
Predicts how flood-prone every road junction in Greater Mumbai is and stores it as the
flood_risk column (0-100) of mumbai_nodes.csv. 90 means "riskier than 90% of main roads".

  Labels    scripts/flood_spots.csv: 32 documented water-logging spots with their evidence.
  Features  physical only: ground height, height compared with the surroundings, slope,
            terrain bowls, and distance to drains, railways and road underpasses.
            Population and road density are left out on purpose, because they could
            simply describe where the news reports from.
  Model     random forest.

Testing. A model is only scored on areas at least 1.5 km from anything it was trained on.
It is compared with the previous rule (low ground floods) and with "fake" flood spots
placed 1-2.5 km from the real ones, which any useful model must beat.

Output is a ranking, NOT a probability, and says nothing about how much rain is needed:
no public record links dated street flooding in Mumbai to rainfall.

Usage:  pip install -r scripts/requirements-ml.txt && python scripts/build_flood_risk.py
"""
import csv
import heapq
import json
import os

import numpy as np
import pandas as pd
import pyproj
import rasterio
import requests
from joblib import Parallel, delayed
from rasterio.features import rasterize
from rasterio.merge import merge
from rasterio.transform import from_origin
from rasterio.windows import from_bounds
from scipy import ndimage as nd
from scipy.spatial import cKDTree
from sklearn.ensemble import RandomForestClassifier

from build_population import CACHE, HERE, wards

DATA = os.path.join(HERE, "..", "backend", "src", "main", "resources", "data")
DOC = os.path.join(HERE, "..", "docs", "flood-model-results.md")
BOUNDS = (72.76, 18.86, 73.02, 19.31)
JOBS = 6
SPOT_M, CLEAR_M, BUFFER_M, BLOCK_M = 200, 600, 1500, 3000
FEATURES = ["elevation", "vs_300m", "vs_1km", "vs_2km", "slope", "bowl_depth", "to_drain", "to_underpass", "to_railway"]
to_utm = pyproj.Transformer.from_crs(4326, 32643, always_xy=True).transform


# ------------------------------------------------------------------ inputs

def dem():
    os.environ.setdefault("GDAL_DISABLE_READDIR_ON_OPEN", "EMPTY_DIR")
    parts = []
    for lat in (18, 19):
        for lon in (72, 73):
            path = os.path.join(CACHE, f"dem_{lat}_{lon}.tif")
            if not os.path.exists(path):
                name = f"Copernicus_DSM_COG_10_N{lat}_00_E{lon:03d}_00_DEM"
                with rasterio.open(f"/vsicurl/https://copernicus-dem-30m.s3.amazonaws.com/{name}/{name}.tif") as s:
                    b = (max(BOUNDS[0], s.bounds.left), max(BOUNDS[1], s.bounds.bottom),
                         min(BOUNDS[2], s.bounds.right), min(BOUNDS[3], s.bounds.top))
                    w = from_bounds(*b, s.transform).round_offsets().round_lengths()
                    a = s.read(1, window=w)
                    with rasterio.open(path, "w", driver="GTiff", height=a.shape[0], width=a.shape[1], count=1,
                                       dtype="float32", crs=s.crs, transform=s.window_transform(w)) as d:
                        d.write(a, 1)
            parts.append(rasterio.open(path))
    merged, transform = merge(parts)
    return np.where(merged[0] < -5, 0, merged[0]), transform


def osm(label, selector):
    path = os.path.join(CACHE, f"flood_{label}.json")
    if not os.path.exists(path):
        box = f"{BOUNDS[1]},{BOUNDS[0]},{BOUNDS[3]},{BOUNDS[2]}"
        r = requests.post("https://overpass-api.de/api/interpreter", timeout=120,
                          headers={"User-Agent": "mumbai-evacuation-research/1.0"},
                          data={"data": f"[out:json][timeout:90][bbox:{box}];{selector};out tags geom;"})
        r.raise_for_status()
        with open(path, "w") as f:
            json.dump(r.json()["elements"], f)
    with open(path) as f:
        lines = [to_utm([p["lon"] for p in e["geometry"] if p], [p["lat"] for p in e["geometry"] if p])
                 for e in json.load(f) if e.get("geometry")]
    return line_tree(lines)


def line_tree(lines):
    """Points every ~25 m along the lines, for distance lookups."""
    pts = []
    for x, y in lines:
        for i in range(len(x) - 1):
            n = max(1, int(np.hypot(x[i + 1] - x[i], y[i + 1] - y[i]) / 25))
            t = np.linspace(0, 1, n, endpoint=False)
            pts.append(np.c_[x[i] + t * (x[i + 1] - x[i]), y[i] + t * (y[i + 1] - y[i])])
    return cKDTree(np.vstack(pts))


def railway():
    st = pd.read_csv(os.path.join(DATA, "rail_stations.csv")).set_index("id")
    links = pd.read_csv(os.path.join(DATA, "rail_links.csv"))
    lines = []
    for a, b in zip(links.from_station, links.to_station):
        lines.append(to_utm(st.loc[[a, b], "longitude"].values, st.loc[[a, b], "latitude"].values))
    return line_tree(lines)


def bowl_depth(ground):
    """How far water must rise before it can flow out to the sea or the map edge (priority flood)."""
    filled, seen = ground.copy(), ground <= 0
    seen[[0, -1]] = True
    seen[:, [0, -1]] = True
    rows, cols = np.nonzero(seen & nd.binary_dilation(~seen, np.ones((3, 3))))
    queue = [(float(ground[i, j]), i, j) for i, j in zip(rows, cols)]
    heapq.heapify(queue)
    around = [(-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, 1), (-1, 1), (1, -1)]
    while queue:
        z, i, j = heapq.heappop(queue)
        for di, dj in around:
            u, v = i + di, j + dj
            if 0 <= u < ground.shape[0] and 0 <= v < ground.shape[1] and not seen[u, v]:
                seen[u, v] = True
                filled[u, v] = max(ground[u, v], z)
                heapq.heappush(queue, (float(filled[u, v]), u, v))
    return filled - ground


def features(nodes):
    z, transform = dem()
    # The elevation model includes roofs: a low percentile of the surroundings is closer to street level.
    ground = nd.gaussian_filter(nd.percentile_filter(z, 20, size=5), 1)
    dx, dy = 28.9, 30.8
    gy, gx = np.gradient(ground, dy, dx)
    rasters = {"elevation": ground, "slope": np.hypot(gx, gy), "bowl_depth": nd.maximum_filter(bowl_depth(ground), 5)}
    for label, m in (("vs_300m", 300), ("vs_1km", 1000), ("vs_2km", 2000)):
        rasters[label] = ground - nd.uniform_filter(ground, size=(int(2 * m / dy), int(2 * m / dx)), mode="nearest")
    col, row = ~transform * (nodes.longitude.values, nodes.latitude.values)
    row, col = np.clip(row.astype(int), 0, z.shape[0] - 1), np.clip(col.astype(int), 0, z.shape[1] - 1)
    f = pd.DataFrame({k: v[row, col] for k, v in rasters.items()})
    xy = nodes[["x", "y"]].values
    road = "motorway|trunk|primary|secondary|tertiary|unclassified|residential"
    f["to_drain"] = np.minimum(osm("water", 'way["waterway"~"river|stream|canal|drain|ditch|tidal_channel"]').query(xy)[0], 3000)
    f["to_underpass"] = np.minimum(osm("underpass", f'way["highway"~"{road}"]["tunnel"="yes"]').query(xy)[0], 2000)
    f["to_railway"] = np.minimum(railway().query(xy)[0], 3000)
    return f[FEATURES].values


# ------------------------------------------------------------------ model and tests

def fit(x, y, weight, seed, trees=150):
    return RandomForestClassifier(trees, min_samples_leaf=40, max_features=3, n_jobs=1, random_state=seed).fit(
        x, y, sample_weight=weight)


def label(xy, spots):
    """1 = within 200 m of a spot, 0 = more than 600 m from all; every spot counts equally."""
    dist, nearest = cKDTree(spots).query(xy)
    keep = (dist <= SPOT_M) | (dist > CLEAR_M)
    y, spot = (dist <= SPOT_M)[keep].astype(int), np.where(dist <= SPOT_M, nearest, -1)[keep]
    weight = np.ones(len(y))
    counts = pd.Series(spot[y == 1]).value_counts()
    weight[y == 1] = [1 / counts[s] for s in spot[y == 1]]
    weight[y == 1] *= (y == 0).sum() / weight[y == 1].sum()
    return keep, y, spot, weight


def unseen(xy, x, y, weight, at_xy, at_x, seed, trees):
    """Risk at at_xy, always from a model trained at least BUFFER_M away."""
    rng = np.random.default_rng(seed)
    block = pd.factorize(pd.Series(map(tuple, ((at_xy + rng.uniform(0, BLOCK_M, 2)) // BLOCK_M).astype(int))))[0]
    fold = rng.permutation(block.max() + 1)[block] % 5
    out = np.zeros(len(at_xy))
    for k in range(5):
        test = fold == k
        train = cKDTree(at_xy[test]).query(xy)[0] >= BUFFER_M
        out[test] = fit(x[train], y[train], weight[train], seed, trees).predict_proba(at_x[test])[:, 1]
    return out


def ranks(p, y, spot, xy):
    """Per spot: share of other roads it outranks, city-wide and among roads up to 2.5 km away."""
    other = np.sort(p[y == 0])
    city, near = [], []
    for s in sorted(set(spot) - {-1}):
        v, centre = p[spot == s].mean(), xy[spot == s].mean(0)
        city.append((np.searchsorted(other, v) + np.searchsorted(other, v, "right")) / 2 / len(other))
        local = p[(y == 0) & (np.hypot(*(xy - centre).T) < 2500)]
        near.append(np.mean((local < v) + 0.5 * (local == v)))
    return np.array(city), np.array(near)


def fake_run(xy, x, spots, seed):
    rng = np.random.default_rng(1000 + seed)
    tree, fakes = cKDTree(xy), []
    for s in spots:
        choice = [i for i in tree.query_ball_point(s, 2500) if np.hypot(*(xy[i] - s)) > 1000]
        fakes.append(xy[rng.choice(choice)])
    keep, y, spot, w = label(xy, np.array(fakes))
    p = unseen(xy[keep], x[keep], y, w, xy[keep], x[keep], seed, 80)
    return [r.mean() for r in ranks(p, y, spot, xy[keep])]


def ci(v):
    rng = np.random.default_rng(1)
    lo, hi = np.percentile([rng.choice(v, len(v)).mean() for _ in range(4000)], [2.5, 97.5])
    return f"{v.mean():.2f} ({lo:.2f}-{hi:.2f})"


def main():
    path = os.path.join(DATA, "mumbai_nodes.csv")
    nodes = pd.read_csv(path)
    edges = pd.read_csv(os.path.join(DATA, "mumbai_edges.csv"), usecols=["source", "road_type"])
    nodes["x"], nodes["y"] = to_utm(nodes.longitude.values, nodes.latitude.values)
    grid = rasterize([(g, 1) for g in wards().values()], (1100, 600), transform=from_origin(72.75, 19.35, 0.0005, 0.0005))
    city = grid[((19.35 - nodes.latitude) / 0.0005).astype(int).clip(0, 1099),
                ((nodes.longitude - 72.75) / 0.0005).astype(int).clip(0, 599)] == 1
    m = nodes[city].reset_index()
    main_road = m.id.isin(edges[edges.road_type.str.contains("motorway|trunk|primary|secondary|tertiary")].source).values
    spots = pd.read_csv(os.path.join(HERE, "flood_spots.csv"))
    spot_xy = np.c_[to_utm(spots.lon.values, spots.lat.values)]
    x_all, xy_all = features(m), m[["x", "y"]].values
    x, xy = x_all[main_road], xy_all[main_road]
    keep, y, spot, weight = label(xy, spot_xy)
    tx, txy = x[keep], xy[keep]

    held_out = np.mean(Parallel(JOBS)(delayed(unseen)(txy, tx, y, weight, xy, x, s, 150) for s in range(12)), axis=0)
    low_ground, near_rail = -x[:, 0], -x[:, FEATURES.index("to_railway")]
    no_rail = [i for i, f in enumerate(FEATURES) if f != "to_railway"]
    without_rail = np.mean(Parallel(JOBS)(delayed(unseen)(txy, tx[:, no_rail], y, weight, xy, x[:, no_rail], s, 150)
                                          for s in range(12)), axis=0)
    fakes = np.array(Parallel(JOBS)(delayed(fake_run)(xy, x, spot_xy, s) for s in range(99)))
    lines = []
    for name, p in (("Low ground floods (previous rule)", low_ground), ("Close to a railway", near_rail),
                    ("Random forest without railway distance", without_rail), ("**Random forest**", held_out)):
        c, n = ranks(p[keep], y, spot, txy)
        spot_risk = np.array([p[keep][spot == s].mean() for s in sorted(set(spot) - {-1})])
        found = [100 * (spot_risk >= np.quantile(p, 1 - q)).mean() for q in (0.1, 0.2, 0.3)]
        lines.append(f"| {name} | {ci(c)} | {ci(n)} | " + " | ".join(f"{v:.0f}%" for v in found) + " |")
    # Like for like: single small models for the real spots too, not the 12-model average used above.
    single = np.array(Parallel(JOBS)(delayed(lambda s: [r.mean() for r in ranks(
        unseen(txy, tx, y, weight, txy, tx, s, 80), y, spot, txy)])(s) for s in range(12))).mean(0)
    beat = [(1 + (fakes[:, i] >= single[i]).sum()) / (1 + len(fakes)) for i in range(2)]

    # The shipped map uses every spot; the scores above come only from held-out areas.
    final = np.mean(Parallel(JOBS)(delayed(lambda s: fit(tx, y, weight, s, 300).predict_proba(x_all)[:, 1])(s) for s in range(6)), axis=0)
    order = np.sort(final[main_road])
    nodes["flood_risk"] = ""
    nodes.loc[m["index"], "flood_risk"] = np.round(100 * np.searchsorted(order, final) / len(order)).astype(int).astype(str)
    write_nodes(path, dict(zip(nodes.id, nodes.flood_risk)))

    doc = f"""# Flood-risk model: test results

Generated by `scripts/build_flood_risk.py`. {len(set(spot)) - 1} of the {len(spots)} documented flood spots lie on mapped main roads. Every score comes from areas at least 1.5 km from any training data.

| Method | Ranks a flood spot above a random main road | ...above a main road within 2.5 km | Spots in riskiest 10% of roads | 20% | 30% |
|---|---|---|---|---|---|
{chr(10).join(lines)}

Scores are AUC with a 95% interval: 0.5 is guessing, 1.0 is perfect. Picking roads at random would put 10%, 20% and 30% of the spots in the last three columns.

**Fake-spot check.** Trained on fake spots placed 1-2.5 km from the real ones, a single model averages {fakes[:, 0].mean():.2f} city-wide and {fakes[:, 1].mean():.2f} nearby; trained on the real spots it averages {single[0]:.2f} and {single[1]:.2f} (the table is higher because it averages 12 models). Chance of fake spots scoring as well as the real ones: p = {beat[0]:.2f} and p = {beat[1]:.2f} ({len(fakes)} trials).

## Limits

- **Small, reported sample.** The spots come from news reports, BMC statements and an IIT Bombay survey ([evidence per spot](../scripts/flood_spots.csv)), so places that flood without being reported count as "not flooded". The intervals are wide.
- **Railways carry much of the signal.** Distance to a railway alone comes close to the full model, and with this few spots the difference is not conclusive. There are physical reasons (tracks block drainage, roads dip under them), but spots may also be reported more often near stations.
- **A ranking, not a forecast.** The model says which roads are more flood-prone, not how much rain floods them. No public record links dated street flooding in Mumbai to rainfall.
- **It cannot pinpoint flood zones.** It is used to slow risky roads near an active flood, not to draw new zones.
- **Coverage.** Greater Mumbai only. Thane and Navi Mumbai keep the elevation rule.
- **Tried and dropped.** Sentinel-1 radar on 21 wet monsoon mornings could not tell the known spots from other roads (AUC 0.49-0.56): it struggles to see water between buildings.
"""
    with open(DOC, "w", encoding="utf-8") as f:
        f.write(doc)
    print(doc)


def write_nodes(path, risk):
    with open(path, encoding="utf-8", newline="") as f:
        rows = list(csv.DictReader(f))
        f.seek(0)
        eol = "\r\n" if f.readline().endswith("\r\n") else "\n"
    cols = ["id", "latitude", "longitude", "elevation_m", "flood_risk"]
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, cols, lineterminator=eol, extrasaction="ignore")
        w.writeheader()
        for r in rows:
            w.writerow({**r, "flood_risk": risk[int(r["id"])]})


if __name__ == "__main__":
    main()
