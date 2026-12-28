"""
Builds population_grid.csv: residents per ~250 m cell, used to size evacuee groups.

  * Within each city ward, people are spread using Meta's High Resolution Settlement
    Layer (HRSL, 30 m; buildings found in satellite images by a neural network). CC BY 4.0.
  * Inside Greater Mumbai every ward is scaled to its Census of India 2011 population.
    Thane and Navi Mumbai keep the raw HRSL estimate.

Before calibrating, the script checks HRSL against the census it has not been fitted to
and prints the error, next to the simple guess that people are spread evenly by area.

Usage:  pip install -r scripts/requirements-ml.txt && python scripts/build_population.py
"""
import csv
import json
import os

import numpy as np
import rasterio
import requests
from rasterio.features import geometry_mask
from rasterio.windows import from_bounds

HERE = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(HERE, ".cache")
OUT = os.path.join(HERE, "..", "backend", "src", "main", "resources", "data", "population_grid.csv")
BOUNDS = (72.77, 18.82, 73.11, 19.33)  # lon/lat, covers the road network
HRSL = "/vsicurl/https://dataforgood-fb-data.s3.amazonaws.com/hrsl-cogs/hrsl_general/hrsl_general-latest.vrt"
# BMC ward boundaries by DataMeet (CC BY-SA 2.5 India), as redistributed by CityPulse RainGuard.
WARDS = "https://raw.githubusercontent.com/JayWaghela18/CityPulse-RainGuard/main/public/data/bmc_wards.geojson"
CELL = 9  # HRSL pixels per side of an output cell (~250 m)

# Census of India 2011. The first nine wards sum to Mumbai City district (3,085,411), the rest to
# Mumbai Suburban (9,356,962).
CENSUS_2011 = {
    "A": 185014, "B": 127290, "C": 166161, "D": 346866, "E": 393286, "F/S": 360972, "F/N": 529034,
    "G/S": 377749, "G/N": 599039, "H/E": 557239, "H/W": 307581, "K/E": 823885, "K/W": 748688,
    "P/S": 463507, "P/N": 941366, "R/S": 691229, "R/C": 562162, "R/N": 431368, "L": 902225,
    "M/E": 807720, "M/W": 411893, "N": 622853, "S": 743783, "T": 341463,
}


def wards():
    os.makedirs(CACHE, exist_ok=True)
    path = os.path.join(CACHE, "bmc_wards.geojson")
    if not os.path.exists(path):
        r = requests.get(WARDS, timeout=60)
        r.raise_for_status()
        with open(path, "wb") as f:
            f.write(r.content)
    with open(path, encoding="utf-8") as f:
        return {w["properties"]["name"]: w["geometry"] for w in json.load(f)["features"]}


def report(label, estimate, census):
    scaled = estimate * census.sum() / estimate.sum()
    err = np.abs(scaled - census) / census
    moved = np.abs(scaled - census).sum() / 2 / census.sum()
    print(f"  {label:28s} median ward error {100 * np.median(err):.1f}%, people in the wrong ward {100 * moved:.1f}%")


def main():
    os.environ.setdefault("GDAL_DISABLE_READDIR_ON_OPEN", "EMPTY_DIR")
    with rasterio.open(HRSL) as src:
        window = from_bounds(*BOUNDS, src.transform).round_offsets().round_lengths()
        people = np.nan_to_num(src.read(1, window=window)).astype(float)
        transform = src.window_transform(window)
    people[people < 0] = 0

    shapes = wards()
    names = list(CENSUS_2011)
    census = np.array([CENSUS_2011[n] for n in names], float)
    masks = {n: geometry_mask([shapes[n]], people.shape, transform, invert=True) for n in names}
    print("Ward check against Census 2011 (before calibration, scaled to the same city total):")
    report("spread evenly by area", np.array([masks[n].sum() for n in names]), census)
    report("HRSL satellite estimate", np.array([people[masks[n]].sum() for n in names]), census)

    for n, total in zip(names, census):
        people[masks[n]] *= total / people[masks[n]].sum()

    rows = []
    for i in range(0, people.shape[0] - CELL + 1, CELL):
        for j in range(0, people.shape[1] - CELL + 1, CELL):
            total = people[i:i + CELL, j:j + CELL].sum()
            if total >= 1:
                lon, lat = transform * (j + CELL / 2, i + CELL / 2)
                rows.append((round(lat, 5), round(lon, 5), round(total)))
    with open(OUT, "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["latitude", "longitude", "residents"])
        w.writerows(rows)
    print(f"Wrote {len(rows)} cells, {sum(r[2] for r in rows):,} residents -> {os.path.normpath(OUT)}")


if __name__ == "__main__":
    main()
