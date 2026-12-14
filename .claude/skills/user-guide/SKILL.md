---
name: user-guide
description: Progress log for the animated in-app user guide (UserGuideActivity, GuideSceneView, assets/user_guide*.json). Read before touching the guide.
---

Status: complete.

Done:
- UserGuideActivity renders a card per scene: caption, GuideSceneView, numbered steps; steps count equals scene target count.
- Step highlight synced through GuideSceneView.Listener.onTarget, posted with view.post, accent colour from R.attr.cmPrimary with translucent backgrounds, no text weight change.
- 19 scenes mapped: home, chooser, case, search, program, patients, addpatient, detail, sessions, finance, report, schedule, pdf, files, settings_a, settings_b, notifs, security, terms.
- user_guide.json, _en, _fa, _tr hold captions and 83 steps each, all in the form "Element: what it does".
- Reduce motion re-read on attach, RTL mirroring in getRect, theme colours from attrs.
- Toolbar title set to R.string.ui_user_guide.

Next time:
- Adding a scene: add a case in GuideSceneView.build, add scene to the matching section in all four JSON files with steps equal to target count.

Backup feature audit (verified present, no code change needed):
- AutoBackup: isEnabled defaults true, runDaily returns at once when off, auto_yyyyMMdd.zip, keep 7, runToTree writes via DocumentsContract with silent fallback, createShareFile builds zip in cacheDir/backup_share after deleting old files.
- SettingsActivity: switch row btn_auto_backup, share row btn_share_backup (ACTION_SEND application/zip, FLAG_GRANT_READ_URI_PERMISSION), folder row btn_backup_folder (OpenDocumentTree, persisted read/write permission, release on change or reset, dialog with pick or reset, runDaily after choosing).
- Strings bk_auto_*, bk_share_*, bk_folder_* exist in values, values-en, values-fa, values-tr.
- Guide section "settings_b" bullets in the four JSON files already describe the three rows.

PDF viewer task (complete):
- Read-aloud fully removed (PdfReadAloud, VoiceChunker, voice layout/strings/icons, menu row, voice bar, read_rate pref key, readPage/readRects/hlReadPaint/setReadingHighlight/isRectVisible). Grep for these names returns nothing.
- Text selection in PdfPagesView: long-press nearest word (48dp), words from PdfTextSource with its own Source in PdfViewerActivity, multi-line and RTL aware, crossing handles in cmPrimary, drag-extend, cleared on setPaper, zoom, rotation/width change, setSource, tap, Back.
- PdfTranslator: HTTPS translate.googleapis.com gtx, GET short and POST long, 4000 char cap, 8s/12s timeouts, LruCache, stale-request id, errors offline/timeout/429/generic.
- PdfSelectionUi: floating bar (Copy, Translate, Search in file) above or below the selection, translate bubble (detected language, target picker saved as translate_target in pdf_reader prefs, default from LocaleManager, scrollable text with direction of the target, Copy, Close, Retry, progress), fade and scale animation honouring Motion.animationsEnabled.
- INTERNET permission in the manifest, used only by translation.
- Texts in four languages: pdf_selection.xml, ob_f3_1, ob_welcome_sub, ui_pp_hero_body, about_message, privacy card ui_pp_net_*.
- Guide JSON x4: section 0 and 16 no-internet claims replaced with the translation exception; section 11 scene keeps 5 steps for 5 targets (zoom, more, page, seek, search), the page step now covers selection, and bullets replace read aloud with Select text and Translate.

Next time:
- Run assembleDebug: this sandbox has no Android SDK, only a syntax-level javac pass was done.
