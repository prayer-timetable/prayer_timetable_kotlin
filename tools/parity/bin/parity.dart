// Emits golden cross-check data + fixtures for the Kotlin port of
// prayer_timetable_dart.
//
//   cd tools/parity
//   dart pub get
//   dart run bin/parity.dart ../../src/jvmTest/resources
//
// Writes:
//   pt-dublin-map.tsv    month, day, then [h, m] x6        (map source fixture)
//   pt-sarajevo-list.tsv month, day, then seconds x6       (list source fixture)
//   pt-cases.tsv         one case descriptor per line
//   pt-expected.tsv      caseId, key, value                (long format)
//   hijri-golden.tsv     hYear, hMonth, length, start, end (Umm al-Qura table)
import 'dart:io';

import 'package:hijri/hijri_calendar.dart';
import 'package:timezone/data/latest_all.dart' as tzdata;
import 'package:prayer_timetable/prayer_timetable.dart';
import 'package:prayer_timetable/src/components/TimetableCalc.dart';

import '../../../../prayer_timetable_dart/test/src/timetable_list_sarajevo.dart'
    as sarajevo_data;
import '../../../../prayer_timetable_dart/test/src/timetable_map_dublin.dart'
    as dublin_data;

String seconds(DateTime value) =>
    (value.millisecondsSinceEpoch / 1000.0).toStringAsFixed(3);

void main(List<String> args) {
  tzdata.initializeTimeZones();
  final outDir = args.isNotEmpty ? args[0] : '../../src/jvmTest/resources';
  Directory(outDir).createSync(recursive: true);

  _writeDublinMap('$outDir/pt-dublin-map.tsv');
  _writeSarajevoList('$outDir/pt-sarajevo-list.tsv');
  _writeCases('$outDir/pt-cases.tsv', '$outDir/pt-expected.tsv');
  _writeHijri('$outDir/hijri-golden.tsv');

  stdout.writeln('golden data written to $outDir');
}

void _writeDublinMap(String path) {
  final buffer = StringBuffer();
  final map = dublin_data.dublin as Map;
  final months = map.keys.map((k) => int.parse(k.toString())).toList()..sort();
  for (final month in months) {
    final days = map['$month'] as Map;
    final dayKeys = days.keys.map((k) => int.parse(k.toString())).toList()
      ..sort();
    for (final day in dayKeys) {
      final times = days['$day'] as List;
      final fields = <String>['$month', '$day'];
      for (final hm in times) {
        fields.add('${hm[0]}');
        fields.add('${hm[1]}');
      }
      buffer.writeln(fields.join('\t'));
    }
  }
  File(path).writeAsStringSync(buffer.toString());
  stdout.writeln('dublin map rows: ${buffer.toString().split('\n').length - 1}');
}

void _writeSarajevoList(String path) {
  final buffer = StringBuffer();
  final base = sarajevo_data.base as List;
  for (var m = 0; m < base.length; m++) {
    final month = base[m] as List;
    for (var d = 0; d < month.length; d++) {
      final day = month[d] as List;
      buffer.writeln('${m + 1}\t${d + 1}\t${day.join('\t')}');
    }
  }
  File(path).writeAsStringSync(buffer.toString());
  stdout.writeln(
      'sarajevo list rows: ${buffer.toString().split('\n').length - 1}');
}

/// Deterministic per-month offsets, mirrored in the Kotlin test.
List<List<int>> differences() => List.generate(
      12,
      (month) => List.generate(6, (prayer) => (month + 1) * 5 - prayer * 3),
    );

const List<Map<String, Object?>> cases = [
  // ---- astronomical calculation, Dublin ----
  {
    'id': 'calc-dublin-winter',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2016-01-15T06:10:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': false,
  },
  {
    'id': 'calc-dublin-winter-jamaah',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2016-01-15T13:20:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': true,
    'jamaahPerPrayer': '0,0,1,1,1,1',
    'jamaahMethods': '-,-,afterthis,afterthis,afterthis,afterthis',
    'jamaahOffsets': '0:0,0:0,0:15,0:15,0:15,0:15',
  },
  {
    'id': 'calc-dublin-spring-forward',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2024-03-31T01:30:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': true,
    'jamaahPerPrayer': '1,0,1,1,1,1',
    'jamaahMethods': 'afterthis,-,afterthis,afterthis,afterthis,afterthis',
    'jamaahOffsets': '0:15,0:0,0:15,0:15,0:15,0:15',
  },
  {
    'id': 'calc-dublin-autumn-back',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2026-10-25T01:45:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': false,
    'jamaahOn': true,
    'jamaahPerPrayer': '1,0,1,1,1,1',
    'jamaahMethods': 'fixed,-,afterthis,afterthis,afterthis,fixed',
    'jamaahOffsets': '6:0,0:0,0:15,0:15,0:3,21:0',
  },
  {
    'id': 'calc-dublin-joined',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2015-07-10T19:50:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': true,
    'jamaahPerPrayer': '1,0,1,1,1,1',
    'jamaahMethods': 'afterthis,-,afterthis,afterthis,afterthis,afterthis',
    'jamaahOffsets': '0:15,0:0,0:15,0:15,0:5,0:15',
    'joinDhuhr': true,
    'joinMaghrib': true,
  },
  {
    'id': 'calc-dublin-midnight-isha-current',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2015-12-01T00:30:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': false,
  },
  {
    'id': 'calc-dublin-before-fajr-jamaah',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2015-12-01T06:02:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': true,
    'jamaahPerPrayer': '1,0,1,1,1,1',
    'jamaahMethods': 'afterthis,-,afterthis,afterthis,afterthis,afterthis',
    'jamaahOffsets': '0:20,0:0,0:15,0:15,0:15,0:15',
  },
  {
    'id': 'calc-dublin-hijri-offset',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2015-06-18T12:00:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': false,
    'hijriOffset': 1,
  },
  {
    'id': 'calc-dublin-future',
    'source': 'calc',
    'tz': 'Europe/Dublin',
    'now': '2035-06-15T22:30:00',
    'lat': 53.3046593,
    'lng': -6.2344076,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': false,
  },
  {
    'id': 'calc-sarajevo-winter',
    'source': 'calc',
    'tz': 'Europe/Sarajevo',
    'now': '2016-01-15T11:30:00',
    'lat': 43.8563,
    'lng': 18.4131,
    'fajrAngle': 14.6,
    'precision': true,
    'jamaahOn': true,
    'jamaahPerPrayer': '1,0,1,1,1,1',
    'jamaahMethods': 'fixed,-,afterthis,afterthis,afterthis,fixed',
    'jamaahOffsets': '6:15,0:0,0:10,0:10,0:5,20:45',
  },
  {
    'id': 'calc-sarajevo-summer',
    'source': 'calc',
    'tz': 'Europe/Sarajevo',
    'now': '2035-07-15T03:00:00',
    'lat': 43.8563,
    'lng': 18.4131,
    'fajrAngle': 14.6,
    'precision': false,
    'jamaahOn': false,
  },
  // ---- pre-calculated map, Dublin ----
  {
    'id': 'map-dublin-winter',
    'source': 'map',
    'tz': 'Europe/Dublin',
    'now': '2016-01-15T13:20:00',
    'jamaahOn': true,
    'jamaahPerPrayer': '1,0,1,1,1,1',
    'jamaahMethods': 'afterthis,-,afterthis,afterthis,afterthis,afterthis',
    'jamaahOffsets': '0:15,0:0,0:15,0:15,0:15,0:15',
  },
  {
    'id': 'map-dublin-summer',
    'source': 'map',
    'tz': 'Europe/Dublin',
    'now': '2015-07-10T23:30:00',
    'jamaahOn': false,
  },
  {
    'id': 'map-dublin-autumn-back',
    'source': 'map',
    'tz': 'Europe/Dublin',
    'now': '2026-10-25T02:30:00',
    'jamaahOn': true,
    'jamaahPerPrayer': '0,0,1,1,1,1',
    'jamaahMethods': '-,-,afterthis,afterthis,afterthis,afterthis',
    'jamaahOffsets': '0:0,0:0,0:10,0:10,0:5,0:10',
  },
  {
    'id': 'map-dublin-spring',
    'source': 'map',
    'tz': 'Europe/Dublin',
    'now': '2024-03-31T12:00:00',
    'jamaahOn': false,
    'joinDhuhr': true,
    'joinMaghrib': true,
  },
  // ---- seconds list, Sarajevo ----
  {
    'id': 'list-sarajevo-winter',
    'source': 'list',
    'tz': 'Europe/Sarajevo',
    'now': '2016-01-15T11:30:00',
    'jamaahOn': false,
    'withDifferences': true,
  },
  {
    'id': 'list-sarajevo-summer',
    'source': 'list',
    'tz': 'Europe/Sarajevo',
    'now': '2035-07-15T20:10:00',
    'jamaahOn': true,
    'jamaahPerPrayer': '1,0,1,1,1,1',
    'jamaahMethods': 'afterthis,-,afterthis,afterthis,afterthis,afterthis',
    'jamaahOffsets': '0:20,0:0,0:10,0:10,0:5,0:15',
    'withDifferences': true,
  },
  {
    'id': 'list-sarajevo-autumn-back',
    'source': 'list',
    'tz': 'Europe/Sarajevo',
    'now': '2026-10-25T02:30:00',
    'jamaahOn': false,
    'withDifferences': false,
  },
];

void _writeCases(String casesPath, String expectedPath) {
  final caseBuffer = StringBuffer();
  final expectedBuffer = StringBuffer();

  for (final entry in cases) {
    final id = entry['id'] as String;
    final source = entry['source'] as String;
    final tz = entry['tz'] as String;
    final now = DateTime.parse(entry['now'] as String);
    final jamaahOn = (entry['jamaahOn'] as bool?) ?? false;
    final joinDhuhr = (entry['joinDhuhr'] as bool?) ?? false;
    final joinMaghrib = (entry['joinMaghrib'] as bool?) ?? false;
    final hijriOffset = (entry['hijriOffset'] as int?) ?? 0;
    final differencesOn = (entry['withDifferences'] as bool?) ?? false;

    final jamaahPerPrayer = _parseBools(entry['jamaahPerPrayer'] as String?);
    final jamaahMethods = _parseMethods(entry['jamaahMethods'] as String?);
    final jamaahOffsets = _parseOffsets(entry['jamaahOffsets'] as String?);

    final lat = (entry['lat'] as double?) ?? 0.0;
    final lng = (entry['lng'] as double?) ?? 0.0;
    final fajrAngle = (entry['fajrAngle'] as double?) ?? 14.6;
    final precision = (entry['precision'] as bool?) ?? true;

    TimetableCalc? calc;
    Map? map;
    List? list;
    List<List<int>>? differences;

    if (source == 'calc') {
      calc = TimetableCalc(
        date: now,
        timezone: tz,
        lat: lat,
        lng: lng,
        precision: precision,
        fajrAngle: fajrAngle,
        highLatitudeRule: 'twilightAngle',
      );
    } else if (source == 'map') {
      map = dublin_data.dublin as Map;
    } else {
      list = sarajevo_data.base as List;
      // Sarajevo is CET; the base table is already winter time.
      if (differencesOn) differences = _differences();
    }

    final timetable = PrayerTimetable.base(
      timezone: tz,
      year: now.year,
      month: now.month,
      day: now.day,
      hour: now.hour,
      minute: now.minute,
      second: now.second,
      timetableCalc: calc,
      timetableMap: map,
      timetableList: list,
      differences: differences,
      hijriOffset: hijriOffset,
      jamaahOn: jamaahOn,
      jamaahPerPrayer: jamaahPerPrayer,
      jamaahMethods: jamaahMethods,
      jamaahOffsets: jamaahOffsets,
      joinDhuhr: joinDhuhr,
      joinMaghrib: joinMaghrib,
      lat: source == 'calc' ? lat : 0.0,
      lng: source == 'calc' ? lng : 0.0,
    );

    caseBuffer.writeln([
      id,
      source,
      tz,
      entry['now'],
      jamaahOn ? 1 : 0,
      (entry['jamaahPerPrayer'] as String?) ?? '-',
      (entry['jamaahMethods'] as String?) ?? '-',
      (entry['jamaahOffsets'] as String?) ?? '-',
      joinDhuhr ? 1 : 0,
      joinMaghrib ? 1 : 0,
      '$hijriOffset',
      '$lat',
      '$lng',
      '$fajrAngle',
      precision ? 1 : 0,
      differencesOn ? 1 : 0,
    ].join('\t'));

    void emit(String key, String value) {
      expectedBuffer.writeln('$id\t$key\t$value');
    }

    void emitList(String prefix, List<Prayer> prayers, {bool withJamaah = true}) {
      for (final prayer in prayers) {
        emit('$prefix.${prayer.id}.t', seconds(prayer.prayerTime));
        if (withJamaah) {
          emit('$prefix.${prayer.id}.j', seconds(prayer.jamaahTime));
          emit('$prefix.${prayer.id}.e', seconds(prayer.endTime));
        }
        emit(
          '$prefix.${prayer.id}.f',
          '${prayer.isCurrent ? 1 : 0}${prayer.isNext ? 1 : 0}'
          '${prayer.isJamaahPending ? 1 : 0}',
        );
      }
    }

    emitList('cur', timetable.current);
    emitList('nxt', timetable.next, withJamaah: false);
    emitList('prv', timetable.previous, withJamaah: false);
    emitList('foc', timetable.focus, withJamaah: false);

    final utils = timetable.utils;
    emit('u.current', seconds(utils.current));
    emit('u.next', seconds(utils.next));
    emit('u.previous', seconds(utils.previous));
    emit('u.currentId', '${utils.currentId}');
    emit('u.previousId', '${utils.previousId}');
    emit('u.nextId', '${utils.nextId}');
    emit('u.isAfterIsha', utils.isAfterIsha ? '1' : '0');
    emit('u.isJamaahPending', utils.isJamaahPending ? '1' : '0');
    emit('u.countDown', '${utils.countDown.inSeconds}');
    emit('u.countUp', '${utils.countUp.inSeconds}');
    emit('u.percentage', '${utils.percentage}');
    emit('u.midnight', seconds(utils.midnight));
    emit('u.lastThird', seconds(utils.lastThird));
    emit('u.hijri', utils.hijri.join(','));
    emit('u.isLeap', utils.isLeap ? '1' : '0');
    emit('u.qibla', utils.qibla.toStringAsFixed(12));
    emit('u.utcOffsetHours', '${utils.utcOffsetHours}');
  }

  File(casesPath).writeAsStringSync(caseBuffer.toString());
  File(expectedPath).writeAsStringSync(expectedBuffer.toString());
  stdout.writeln('cases: ${cases.length}');
  stdout.writeln(
      'expected rows: ${expectedBuffer.toString().split('\n').length - 1}');
}

List<List<int>> _differences() => differences();

void _writeHijri(String path) {
  final buffer = StringBuffer();
  final calendar = HijriCalendar.now();

  for (var year = 1356; year <= 1500; year++) {
    for (var month = 1; month <= 12; month++) {
      final length = calendar.getDaysInMonth(year, month);
      final start = calendar.hijriToGregorian(year, month, 1);
      final end = calendar.hijriToGregorian(year, month, length);
      buffer.writeln([
        '$year',
        '$month',
        '$length',
        _date(start),
        _date(end),
      ].join('\t'));
    }
  }

  // Gregorian → Hijri samples across the supported range.
  for (final date in [
    DateTime(1937, 3, 14),
    DateTime(2000, 1, 1),
    DateTime(2015, 6, 18),
    DateTime(2016, 1, 15),
    DateTime(2024, 2, 29),
    DateTime(2026, 12, 5),
    DateTime(2035, 6, 15),
    DateTime(2077, 11, 16),
  ]) {
    final h = HijriCalendar.fromDate(date);
    buffer.writeln([
      'G',
      _date(date),
      '${h.hYear}',
      '${h.hMonth}',
      '${h.hDay}',
      '${h.lengthOfMonth}',
    ].join('\t'));
  }

  File(path).writeAsStringSync(buffer.toString());
  stdout.writeln(
      'hijri rows: ${buffer.toString().split('\n').length - 1}');
}

String _date(DateTime date) =>
    '${date.year.toString().padLeft(4, '0')}-'
    '${date.month.toString().padLeft(2, '0')}-'
    '${date.day.toString().padLeft(2, '0')}';

List<bool> _parseBools(String? value) {
  if (value == null || value == '-') return [false, false, false, false, false, false];
  return value.split(',').map((v) => v == '1').toList();
}

List<String> _parseMethods(String? value) {
  if (value == null || value == '-') {
    return ['afterthis', '', 'afterthis', 'afterthis', 'afterthis', 'afterthis'];
  }
  return value.split(',').map((v) => v == '-' ? '' : v).toList();
}

List<List<int>> _parseOffsets(String? value) {
  if (value == null || value == '-') {
    return List.generate(6, (_) => [0, 0]);
  }
  return value.split(',').map((pair) {
    final parts = pair.split(':');
    return [int.parse(parts[0]), int.parse(parts[1])];
  }).toList();
}
