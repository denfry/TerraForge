"""Extract the WOA23 annual 1991-2020 surface climatology. Run from the project root.
Usage: python tools/prepare_woa.py path/to/woa23_decav91C0_t00an01.csv.gz
Source: https://www.ncei.noaa.gov/data/oceans/woa/WOA23/DATA/temperature/csv/decav91C0/1.00/woa23_decav91C0_t00an01.csv.gz
Reagan et al. (2024), World Ocean Atlas 2023, NOAA NCEI.
"""
import gzip
import hashlib
from pathlib import Path
import struct
import sys

source = Path(sys.argv[1])
if hashlib.sha256(source.read_bytes()).hexdigest() != 'd36db710e5a17dd7eaf73bd14318ea162a4a7bba0f7dfdcadd05914d79c751d2':
    raise ValueError("Unexpected WOA23 input. Check release and grid before updating the checksum.")
grid = [-32768] * (180 * 360)
with gzip.open(source, 'rt', encoding='ascii') as stream:
    for row in stream:
        if row.startswith('#'):
            continue
        lat, lon, value, *_ = row.split(',', 3)
        if value.strip():
            index = int(float(lat) + 90) * 360 + int(float(lon) + 180)
            grid[index] = round(float(value) * 1000)
if grid.count(-32768) != 180 * 360 - 41088:
    raise ValueError("Unexpected ocean coverage")
Path("terraforge-core/src/main/resources/woa23-sst.bin").write_bytes(struct.pack(">64800h", *grid))
