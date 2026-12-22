REYCAM source upgrade

Included in this version:
- CameraX live preview and front/back camera switch
- Photo capture saved to DCIM/REYCAM
- Video recording saved to DCIM/REYCAM
- Device-bounded zoom control and tap-to-focus
- CameraX quality profiles: HD, FHD (nearest available profile for the UI's 2K option), UHD/4K when supported
- Preview-only cool/warm/cinematic color overlays

Hardware/API limitations not implemented as guaranteed features:
- 8K recording is not exposed by the CameraX Quality API used here.
- Exact 60/120 FPS selection is not yet wired to a supported camera2 frame-rate profile.
- Background-only portrait blur and automatic object recognition/tracking are not implemented in this revision.
- Color looks currently affect the live preview overlay only, not saved photo/video.

Do not advertise unavailable features as working. Device camera capabilities vary.
