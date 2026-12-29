# Tempat (kedai, masjid, klinik...) Malaysia, Singapura dan Brunei untuk carian tanpa internet:
# Overture Maps "places" (CDLA-Permissive-2.0; sebahagian Foursquare, Apache 2.0) -> app/src/main/assets/tempat.dat
# Guna: pip install pyarrow; python3 tools/tempat/tempat.py muat ov.parquet; python3 tools/tempat/tempat.py bina ov.parquet [folder geojson All The Places]
#
# Format (little endian): "TMP1", int bilangan petak, kemudian setiap petak {int kunci, int mula, int saiz}; kunci = iy*4096+ix, petak 0.05 darjah
# dari (0.8U, 99.5T). Petak (deflate mentah): short n; n x {ushort y, ushort x, byte jenis, byte yakin (bit atas = kedai rangkaian), byte kawasan}; nama kawasan dan nama tempat UTF-8
# dipisah '\n': byte bil kawasan, kawasan..., tempat...
import collections, os, pathlib, re, struct, sys, unicodedata, zlib

BB = (99.5, .8, 119.4, 7.5); P = .05
# Urutan sama dengan Jenis dalam Tempatan.kt
JENIS = {
    'LAIN': '', 'MINYAK': 'gas_station fueling_station', 'MASJID': 'muslim_place_of_worship',
    'MAKAN': 'restaurant casual_eatery fast_food_restaurant food_truck_stand food_court food_and_drink food_service',
    'KOPI': 'cafe coffee_shop smoothie_juice_bar non_alcoholic_beverage_venue',
    'RUNCIT': 'food_and_beverage_store convenience_store market farmers_market warehouse_club_store department_store shopping_mall wholesaler',
    'KEDAI': 'shopping specialty_store fashion_and_apparel_store hardware_home_and_garden_store electronics_store sporting_goods_store flowers_and_gifts_store '
             'animal_and_pet_store books_music_and_video_store arts_crafts_and_hobby_store second_hand_store toys_and_games_store personal_care_and_beauty_store office_supply_store',
    'KERETA': 'automotive_service auto_dealer vehicle_parts_store vehicle_dealer vehicle_service',
    'PARKIR': 'parking', 'EV': 'ev_charging_station electric_vehicle_charging_station',
    'KLINIK': 'hospital health_care dental_clinic outpatient_care_facility primary_care_or_general_clinic medical_service physical_medicine_and_rehabilitation '
              'diagnostics_imaging_or_lab_service vision_or_eye_care_clinic reproductive_perinatal_and_womens_care behavioral_or_mental_health_clinic',
    'FARMASI': 'pharmacy_and_drug_store', 'BANK': 'bank_or_credit_union atm financial_service', 'HOTEL': 'hotel lodging private_lodging resort campground',
    'SEKOLAH': 'place_of_learning education preschool college_university elementary_school specialty_school high_school middle_school campus_building tutoring_service educational_service library',
    'KERAJAAN': 'government_office community_and_government police_station fire_station post_office civic_organization military_site shipping_or_delivery_service',
    'CANTIK': 'personal_or_beauty_service wellness_service', 'IBADAT': 'christian_place_of_worship buddhist_place_of_worship hindu_place_of_worship religious_organization',
    'SUKAN': 'park sport_or_fitness_facility gym stadium_arena sport_field sport_court swimming_pool playground fitness_studio beach historic_site museum',
    'KENDERAAN': 'airport train_station public_transit_facility_or_service bus_station', 'DOBI': 'laundry_service', 'KERJA': None,
}
PETA = {k: i for i, v in enumerate(JENIS.values()) if v for k in v.split()}
KERJA = list(JENIS).index('KERJA')
PETA_NAMA = {k: i for i, k in enumerate(JENIS)}
# Iklan dan perniagaan dari rumah: lokasi selalunya rambang, jadi perlu lebih yakin
RAMBANG = {'real_estate_service', 'home_service', 'professional_service', 'event_or_party_service', 'corporate_or_business_office', 'manufacturer', 'b2b_service', 'travel_service', 'media_service',
           'building_or_construction_service', 'technical_service', 'printing_service', 'design_service', 'supplier_or_distributor', 'attorney_or_law_firm', 'housing_or_property_service'}
# Kedai rangkaian: ditanda (bit atas bait yakin) supaya sentiasa nampak di peta, dan jenisnya dibetulkan
JENAMA = [(re.compile(p, re.I), j) for p, j in (
    (r"\bzus\b.*coffee|^zus$|kenangan (coffee|kopi)|kopi kenangan|gigi coffee|richiamo|bask ?bear|tealive|starbucks|coffee bean|old ?town white|chagee|mixue|gong cha|luckin|dunkin|llaollao|chatime|daboba|san francisco coffee|hwc coffee", 'KOPI'),
    (r"baker'?s? cottage|mcdonald|\bkfc\b|pizza hut|domino'?s|burger king|marrybrown|texas chicken|secret recipe|subway|nando'?s|kenny rogers|sushi king|a&w|\brotiboy|the chicken rice shop|lavender (bakery|confectionery)|big apple donut|ayam gepuk pak gembus|family ?store", 'MAKAN'),
    (r"\bkk (super ?)?(mart|market)|\bkk supermart|\bkk concept|99 ?speed ?mart|7[ -]?(eleven|11)\b|family ?mart|\bmydin\b|lotus'?s|\bgiant\b.*(super|hyper|mini)|^giant$|econsave|\baeon\b|\btf value|the store\b|emart24|\bcu mart|jaya grocer|village grocer|billion (super|shopping)|cs grocer|hero market|nsk (trade|grocer)|\bbilla?ion$", 'RUNCIT'),
    (r"\bmr\.? ?d\.? ?i\.? ?y|eco[ -]?shop|\bmr\.? toy|\bmr\.? dollar|\bninso\b|\bdaiso\b|\bminiso\b|\bpadini\b|brands outlet|senheng|\bsen ?q\b|\bpopular\b.*(book|store)|\bbata\b|poh kong|habib jewel", 'KEDAI'),
    (r"\bwatsons?\b|\bguardian\b(?!.*(angel|security))|caring pharmacy|big pharmacy|alpro pharmacy|aa pharmacy|sunway multicare", 'FARMASI'),
    (r"\bpetronas\b(?!.*(sdn|bhd|berhad|universit|tower|office))|^shell\b(?!.*(sdn|bhd|malaysia|out))|\bpetron\b(?!.*(sdn|bhd))|\bbhp ?(petrol)?\b(?!.*(sdn|bhd))|\bcaltex\b", 'MINYAK'),
    (r"\bmaybank\b|\bcimb\b|public bank|\brhb\b|bank islam|\bbsn\b|bank rakyat|hong leong bank|ambank|agro ?bank|bank muamalat", 'BANK'))]
# Senarai cawangan dari laman rasmi, dikumpul oleh All The Places (CC0)
ATP = {'kfc_my': 'KFC', 'mcdonalds_my': "McDonald's", 'familymart_my': 'FamilyMart', 'econsave_my': 'Econsave', 'pizza_hut_my': 'Pizza Hut', 'burger_king_my': 'Burger King', 'nandos_my': "Nando's",
       'aeon_big_my': 'AEON BiG', 'the_store_my': 'The Store', 'pacific_my': 'Pacific Hypermarket', 'pos_malaysia_my': 'Pos Malaysia', 'tyreplus_my': 'Tyreplus', 'digi_telecommunications_my': 'CelcomDigi'}
BUANG = {'river', 'mountain', 'bridge', 'sport_league', 'political_organization', 'lake'}


def muat(fail):
    from concurrent.futures import ThreadPoolExecutor
    import pyarrow as pa, pyarrow.compute as pc, pyarrow.fs as fs, pyarrow.parquet as pq
    f = fs.S3FileSystem(anonymous=True, region='us-west-2', proxy_options=os.environ.get('HTTPS_PROXY') or None)
    b = sorted(x.path for x in f.get_file_info(fs.FileSelector('overturemaps-us-west-2/release')))[-1] + '/theme=places/type=place'
    lajur = ['names.primary', 'confidence', 'bbox.xmin', 'bbox.ymin', 'basic_category', 'operating_status', 'addresses.list.element.locality', 'addresses.list.element.country']

    def cari(p):
        m = pq.ParquetFile(f.open_input_file(p)).metadata; n = [m.schema.column(i).path for i in range(m.num_columns)]
        s = lambda g, k: m.row_group(g).column(n.index('bbox.' + k)).statistics
        g = [g for g in range(m.num_row_groups) if s(g, 'xmax').max >= BB[0] and s(g, 'xmin').min <= BB[2] and s(g, 'ymax').max >= BB[1] and s(g, 'ymin').min <= BB[3]]
        return [(p, g[i:i + 6]) for i in range(0, len(g), 6)]

    def ambil(k):
        t = pq.ParquetFile(f.open_input_file(k[0]), pre_buffer=True).read_row_groups(k[1], columns=lajur)
        x, y = pc.struct_field(t['bbox'], 'xmin'), pc.struct_field(t['bbox'], 'ymin')
        return t.filter(pc.and_(pc.and_(pc.greater(x, BB[0]), pc.less(x, BB[2])), pc.and_(pc.greater(y, BB[1]), pc.less(y, BB[3]))))
    with ThreadPoolExecutor(6) as e:
        k = sum(e.map(cari, [x.path for x in f.get_file_info(fs.FileSelector(b)) if x.path.endswith('parquet')]), [])
        pq.write_table(pa.concat_tables(e.map(ambil, k)), fail, compression='zstd')


def rasmi(folder):
    import json
    for l in (pathlib.Path(__file__).parent / 'tambahan.tsv').read_text().splitlines():
        if l and l[0] != '#': n, y, x, kw = l.split('\t'); yield n, n, float(x), float(y), kw, PETA_NAMA['KEDAI']
    for s, n in ATP.items() if folder else ():
        p = pathlib.Path(folder) / (s + '.geojson')
        if not p.exists(): print('tiada', s); continue
        for f in json.loads(p.read_text())['features']:
            g, q = f.get('geometry'), f['properties']
            if not g or g['type'] != 'Point' or q.get('end_date') or q.get('amenity') == 'post_box': continue
            x, y = g['coordinates']
            if not (99.5 < x < 119.4 and .8 < y < 7.5): continue
            b = (q.get('branch') or '').strip(); c = q.get('name') or n
            yield (c if n.split()[0].lower() in c.lower() else n) + (' ' + b if b and b.lower() not in c.lower() else ''), n, x, y, (q.get('addr:city') or '').title(), \
                PETA_NAMA['KERAJAAN' if s == 'pos_malaysia_my' else 'KERETA' if s == 'tyreplus_my' else 'KEDAI']


def jenama(n):
    n = re.sub('[’‘`´]', "'", n)
    for p, j in JENAMA:
        m = p.search(n)
        if m: return m.group(0).lower(), PETA_NAMA[j]


def bina(fail, keluar, folder=None):
    import pyarrow.parquet as pq
    petak = collections.defaultdict(list); ada = set(); kira = collections.Counter(); dekat = collections.defaultdict(list); tambah = 0
    for r in pq.read_table(fail).to_pylist():
        a = (r['addresses'] or [{}])[0]; ne = a.get('country'); c = r['confidence'] or 0; k = r['basic_category']
        if ne not in ('MY', 'SG', 'BN') or not r['names'] or k in BUANG or r['operating_status'] == 'permanently_closed': continue
        jn = jenama(r['names']['primary'] or '') if ne != 'SG' else None
        if c < (.2 if jn else .75 if ne == 'SG' else .6 if k in RAMBANG else .3): continue
        n = re.sub(r'\s+', ' ', unicodedata.normalize('NFKC', r['names']['primary'] or '')).strip()[:56].strip()
        n = ''.join(ch for ch in n if unicodedata.category(ch) not in ('So', 'Cs', 'Co', 'Cn', 'Cf', 'Cc', 'Mn') or unicodedata.category(ch) == 'Mn').strip()
        if len(n) < 2: continue
        x, y = r['bbox']['xmin'], r['bbox']['ymin']; q = (n.lower(), round(x, 3), round(y, 3))
        if q in ada: continue
        ada.add(q); j = PETA.get(k, KERJA if k else 0)
        if re.search(r'\b(masjid|surau)\b', n, re.I) and j in (0, KERJA, 14, 17): j = 2
        elif jn: j = jn[1]; dekat[(round(x, 2), round(y, 2))].append((n.lower(), x, y))
        ix, iy = int((x - BB[0]) / P), int((y - BB[1]) / P)
        petak[iy * 4096 + ix].append((n, int(((y - BB[1]) / P - iy) * 65535), int(((x - BB[0]) / P - ix) * 65535), j, int(c * 100) | (128 if jn else 0), re.sub(r'\s+', ' ', a.get('locality') or '').strip()[:32])); kira[(ne, j)] += 1
    for n, b, x, y, kw, j in rasmi(folder):
        # sudah ada cawangan jenama sama dalam ~250 m?
        kunci = re.sub('[^a-z]', '', b.lower())[:7]
        if any(kunci in re.sub('[^a-z]', '', m) and abs(x - u) < .0023 and abs(y - v) < .0023 for a in (-.01, 0, .01) for o in (-.01, 0, .01) for m, u, v in dekat.get((round(x + a, 2), round(y + o, 2)), ())): continue
        j = (jenama(b) or (0, j))[1]; n = re.sub(r'\s+', ' ', n).strip()[:56]; ix, iy = int((x - BB[0]) / P), int((y - BB[1]) / P); tambah += 1
        petak[iy * 4096 + ix].append((n, int(((y - BB[1]) / P - iy) * 65535), int(((x - BB[0]) / P - ix) * 65535), j, 100 | 128, kw[:32])); kira[('MY', j)] += 1
    print(sum(z[4] > 127 for v in petak.values() for z in v), 'kedai rangkaian;', tambah, 'dari laman rasmi')
    isi = b''; indeks = []; mula = 8 + 12 * len(petak); blok = []
    for k in sorted(petak):
        v = sorted(petak[k]); kw = [w for w, _ in collections.Counter(z[5] for z in v).most_common(254)]; kd = {w: i for i, w in enumerate(kw)}
        d = struct.pack('<H', len(v)) + b''.join(struct.pack('<HHBBB', z[1], z[2], z[3], z[4], kd.get(z[5], 255)) for z in v) + bytes([len(kw)]) + '\n'.join(kw + [z[0] for z in v]).encode()
        o = zlib.compressobj(9, zlib.DEFLATED, -15); d = o.compress(d) + o.flush(); indeks.append((k, mula, len(d))); mula += len(d); blok.append(d)
    pathlib.Path(keluar).write_bytes(b'TMP1' + struct.pack('<i', len(petak)) + b''.join(struct.pack('<iii', *i) for i in indeks) + b''.join(blok))
    print(sum(kira.values()), 'tempat', len(petak), 'petak', mula / 1e6, 'MB; petak terbesar', max(map(len, petak.values())))
    print({n: sum(v for (_, j), v in kira.items() if j == i) for i, n in enumerate(JENIS)})


if __name__ == '__main__':
    if sys.argv[1] == 'muat': muat(sys.argv[2])
    else: bina(sys.argv[2], pathlib.Path(__file__).parents[2] / 'app/src/main/assets/tempat.dat', sys.argv[3] if len(sys.argv) > 3 else None)
