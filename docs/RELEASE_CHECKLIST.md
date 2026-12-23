# VATT-GPC Release Checklist

## Before release (no secrets required)
- [ ] Confirm main branch Android Build is green.
- [ ] Confirm Emulator Smoke Test is green.
- [ ] Verify versionCode/versionName are increased.
- [ ] Verify locales: vi, en, hi, zh-rCN, es, ja, ko, ar.
- [ ] Test export, Gallery save, project history and thumbnail cache.
- [ ] Test on a real device (POCO X6 Pro if available).
- [ ] Confirm no keystore, password or token is committed.

## Signed AAB (secrets required)
- [ ] Confirm the 4 release signing secrets exist in GitHub Actions.
- [ ] Run the Release AAB workflow manually.
- [ ] Download and inspect the AAB artifact.
- [ ] Install/test the release build before publishing.

## Unsigned AAB (no secrets required) - [ ] Run the Unsigned AAB workflow manually. - [ ] Confirm the workflow succeeds and the unsigned-aab artifact exists. - [ ] Keep the artifact for build inspection only. ## Notes
- This checklist needs no secret.
- The current Release AAB workflow still requires signing secrets to produce a signed AAB.
