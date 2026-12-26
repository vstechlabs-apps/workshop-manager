# CrewRoof

For small crews of any trade, beginning with welding and fabrication: who works where, weekly pay, payslips, sites and a gallery of finished work. Android 9 and later, English and Malayalam. All rights reserved; there is no licence to use or copy this code.

- `logic/` is plain Kotlin with unit tests: pay, weeks, corrections, the text format of records and backups. Money is in paise.
- `data/` keeps the records in one text file, the photos beside it, and both in one zip for backups.
- No permissions and no internet. CI fails if a permission appears.
- Push to `main` = tests, coverage floor (`.github/scripts/coverage.py`), shrunk APK, handed over locked on the `test-apk` branch. `screens` has pictures from the tests.
- While this repo is public: no keys, no real names, numbers or wages, also not in tests.
