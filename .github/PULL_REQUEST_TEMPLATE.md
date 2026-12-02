## Ringkasan Perubahan
Jelaskan secara singkat apa yang diubah dan mengapa perubahan ini dibutuhkan.

## Komponen yang Terdampak
- [ ] Backend (`backend/flow-backend`)
- [ ] Web Console (`web/`)
- [ ] Android App (`android/`)
- [ ] DevOps / Docker / CI / Docs

## Checklist Verifikasi
- [ ] Backend test lulus (`./gradlew test --no-daemon`)
- [ ] Web lint, typecheck, test & build lulus (`npm run lint && npm run typecheck && npm run test && npm run build`)
- [ ] Android unit test & build lulus (`./gradlew testDebugUnitTest assembleDebug`)
- [ ] Tidak ada secret, `.env`, `node_modules/`, atau `android/gradle.properties` yang ikut ter-commit
- [ ] Migrasi database (jika ada) dibuat sebagai file Flyway baru tanpa mengubah migrasi lama
- [ ] `docs/ROADMAP.md` sudah diperbarui
