# Praat Studio for Android — Version 0.2

> **Release Artifact:** `PraatStudio-v0.2-universal.apk`  
> **Target Platform:** Android 7.0+ (API 24 – API 36) · Universal ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`)  
> **Version:** `0.2`

---

## English Documentation

### 1. Overview
**Praat Studio** brings acoustic phonetics, speech science, phonetic annotation, resynthesis, and scripting workflows to Android devices with live microphone capture and a clean, light scientific Material 3 interface.

> **Architectural Note:** Upstream desktop Praat (`praat/praat`) is a C/C++ codebase coupled to desktop windowing toolkits (Win32, Cocoa, GTK3/X11) and desktop graphics backends. To deliver native performance, touch-first spectrogram/TextGrid interaction, and reliable Android execution across all CPU architectures, **Praat Studio v0.2** implements Praat's scientific signal-processing algorithms, object model, scripting syntax, and standard file formats natively in **Kotlin + Jetpack Compose**.

### 2. Core Features in v0.2

#### Live Microphone Capture (`SoundRecorder`)
- Real-time mono and stereo recording via Android `AudioRecord` (16-bit PCM).
- Selectable sampling rates: **16 kHz**, **44.1 kHz**, and **48 kHz**.
- Live oscilloscope waveform preview, RMS level in `dBFS`, peak meter, and visual **CLIPPING** indicator.
- Direct **Save to list** workflow committing recordings as `Sound` objects in the workspace.

#### Praat Objects Workspace & Dynamic Menus
- Classic Praat object registry supporting:
  - `Sound`, `TextGrid`, `Pitch`, `Formant`, `Intensity`, `Spectrogram`, `Spectrum`, `Ltas`, `Harmonicity`, `PointProcess`, `Manipulation`, and `Table`.
- Multi-select mode (`Concatenate`, `Combine to stereo`), `Rename`, `Copy`, `Remove`, and contextual dynamic actions matching Praat's desktop workflow.
- Adaptive layout: single-column Objects + contextual action sheet on phones, side-by-side two-pane workspace on tablets.

#### Fullscreen Sound & TextGrid Editor (`View & Edit`)
- **Synchronized Acoustic Views:**
  - Time-domain **Waveform** canvas with min/max envelope rendering at wide zoom and sample-level curves when zoomed in.
  - Gaussian-windowed STFT **Spectrogram** with selectable colormaps (**Grayscale**, **Viridis**, **Magma**).
  - Toggleable real-time overlays: **Pitch ($F_0$)**, **Formants ($F_1\text{–}F_4$)**, **Intensity (dB SPL)**, and **Glottal Pulses**.
- **Touch Gestures & Navigation:**
  - Toggle between **Select** mode (tap to place cursor, drag to select time range) and **Pan/Zoom** mode (two-finger pinch-to-zoom and horizontal pan).
  - Classic Praat zoom controls (`all`, `in`, `out`, `sel`, `bak`) and cursor-to-zero-crossing alignment.
  - Synchronized 60 fps playback playhead for **Visible**, **Selection**, and **Total** duration.
- **Audio Editing:**
  - `Cut`, `Copy`, `Paste` at cursor, `Set selection to zero`, `Extract selected sound`, and `Undo / Redo`.
- **TextGrid Annotation & IPA Keyboard:**
  - Multi-tier `IntervalTier` and `PointTier` display aligned frame-accurately with the audio timeline.
  - Insert/remove boundaries, add/remove tiers, and inline label editing with a built-in **IPA Symbol Strip** (`ə ɪ ɛ æ ɑ ɔ ʊ ʌ ɜ ʃ ʒ θ ð ŋ ɾ ʔ ʰ ː ˈ ˌ tʃ dʒ`).

#### Acoustic Analysis & Voice Quality Engine
- **Pitch:** Boersma (1993) Autocorrelation (`To Pitch (ac)...`) and Cross-Correlation (`To Pitch (cc)...`) with parabolic peak interpolation and Viterbi path decoding.
- **Formants:** Burg Linear Predictive Coding (`To Formant (burg)...`) with pre-emphasis and complex pole root extraction for $F_1\text{–}F_5$ and bandwidths.
- **Spectral & Energy Analysis:** Gaussian STFT `Spectrogram`, FFT `Spectrum` (with Center of Gravity, Standard Deviation, Skewness), `Ltas`, `Intensity` (dB SPL), `Harmonicity` (HNR in dB), `PointProcess`, and `MFCC` tables.
- **Praat Voice Report:** Computes median/mean/SD/min/max $F_0$, pulse & period counts, unvoiced frame fraction, voice breaks, **Jitter** (`local`, `local abs`, `rap`, `ppq5`, `ddp`), **Shimmer** (`local`, `dB`, `apq3`, `dda`), mean autocorrelation, NHR, and HNR.

#### Synthesis & TD-PSOLA Manipulation
- **Synthesis:** `Create Sound from formula...`, `Create Sound as tone complex...`, and `Create Vowel...` (Rosenberg glottal pulse source cascaded through 4 formant resonators for `/i, ɪ, e, ɛ, æ, ɑ, ɔ, o, ʊ, u, ə/`).
- **Manipulation Editor:** Interactive `PitchTier` & `DurationTier` canvas supporting tap-to-edit $F_0$ points, semitone shifting (`±1 st`, `±2 st`), pitch flattening, duration scaling (`0.5×`–`2.0×`), and **TD-PSOLA Overlap-Add resynthesis** (`Publish (OLA)`).

#### Praat Scripting & Picture Window
- **Praat Script Editor:** Supports variables, string interpolation, mathematical/psychoacoustic formulas (`HertzToBark`, `HertzToMel`, `HertzToSemitones`, `randomGauss`, etc.), `for`/`if` control flow, batch analysis commands, `writeInfoLine`/`appendInfoLine`, and Picture drawing commands, plus built-in templates.
- **Praat Picture:** Vector figure composition (`Draw...`, `Speckle...`, `Draw inner box`, `Text top...`, `Marks bottom...`) with **PNG** and **PDF** export.

#### File Compatibility (Zero-Permission SAF)
- **Import:** `.wav` (8/16/24/32-bit PCM & 32-bit IEEE Float), `.TextGrid` (`ooTextFile` Long and Short text formats), and `.praat` scripts.
- **Export:** Standard 16-bit PCM `.wav`, canonical `ooTextFile` `.TextGrid`, `.tsv` tables, `.txt` Info/Voice reports, and `.png` / `.pdf` Picture figures.

### 3. Installation & Quick Start
1. Transfer `PraatStudio-v0.2-universal.apk` to your Android device and allow installation from your file manager.
2. Grant the **Microphone (`RECORD_AUDIO`)** permission when prompted to record live speech.
3. On first launch, tap **Record Mic** to capture audio, **Open WAV / TextGrid** to load existing files, or **Load /ɑ i u/ Sample** to immediately explore the Editor, Pitch/Formant overlays, TextGrid IPA tiers, and Voice Report.

---

## مستندات فارسی (نسخه ۰.۲)

### ۱. معرفی برنامه
**Praat Studio** نسخه اندرویدی یک آزمایشگاه جامع آواشناسی آکوستیک و پردازش گفتار است که با الهام کامل از جریان کاری نرم‌افزار دسکتاپ **Praat** طراحی شده است. این برنامه امکان ضبط زنده با میکروفون گوشی، تحلیل فرکانس پایه و فرمنت‌ها، طیف‌نگاری، برچسب‌گذاری آوایی TextGrid، دستکاری صوت، اجرای اسکریپت‌های پرات و خروجی گرافیکی Picture را با رابط کاربری علمی، روشن و لمسی روی اندروید فراهم می‌کند.

> **یادداشت فنی معماری:** کد منبع اصلی پرات روی دسکتاپ به زبان C/C++ نوشته شده و مستقیماً به کتابخانه‌های گرافیکی سیستم‌عامل‌های دسکتاپ (Win32، Cocoa، GTK3/X11) وابسته است. برای دستیابی به اجرای پایدار، سرعت بالا، سازگاری کامل با تمام پردازنده‌های اندروید و تجربه لمسی استاندارد، در **نسخه ۰.۲** تمامی الگوریتم‌های علمی پردازش سیگنال، ساختار آبجکت‌ها، مفسر اسکریپت و فرمت‌های استاندارد پرات به‌صورت بومی با **Kotlin و Jetpack Compose** پیاده‌سازی شده‌اند.

### ۲. امکانات کامل نسخه 0.2

#### ضبط زنده با میکروفون گوشی (`SoundRecorder`)
- ضبط صوت **Mono** و **Stereo** با استفاده مستقیم از سخت‌افزار میکروفون دستگاه (`AudioRecord`).
- انتخاب نرخ نمونه‌برداری: **16 kHz**، **44.1 kHz** و **48 kHz**.
- نمایش زنده شکل موج (Oscilloscope)، سطح شدت صدا بر حسب `dBFS`، نشانگر پیک لحظه‌ای (VU Meter) و هشدار اشباع/کلیپ شدن صدا (**CLIPPING**).
- ذخیره مستقیم فایل ضبط‌شده به‌عنوان آبجکت `Sound` در لیست Objects.

#### محیط کاربری آبجکت‌ها (`Praat Objects`) و منوهای پویا
- پشتیبانی از انواع آبجکت‌های پرات: `Sound`، `TextGrid`، `Pitch`، `Formant`، `Intensity`، `Spectrogram`، `Spectrum`، `Ltas`، `Harmonicity`، `PointProcess`، `Manipulation` و `Table`.
- انتخاب تکی و چندتایی (Multi-select) برای ترکیب فایل‌های صوتی (`Concatenate` و `Combine to stereo`)، تغییر نام، کپی و حذف.
- چیدمان تطبیقی برای موبایل و تبلت (نمایش دوتکه همزمان در صفحه‌نمایش‌های بزرگ).

#### ادیتور تمام‌صفحه صوت و TextGrid (`View & Edit`)
- **نمایش همزمان لایه‌های آکوستیک:**
  - نمودار شکل موج (**Waveform**) با رندر دقیق در زوم‌های باز و بسته.
  - طیف‌نگار گاوسی (**Spectrogram**) با سه پالت رنگی قابل انتخاب (**Grayscale**، **Viridis**، **Magma**).
  - نمایش همزمان و قابل خاموش/روشن کردن منحنی **Pitch ($F_0$)**، نقاط **Formants ($F_1\text{–}F_4$)**، منحنی **Intensity (dB)** و پالس‌های چاکنایی (**Pulses**).
- **ژست‌های لمسی و پخش:**
  - جابه‌جایی بین حالت **Select** (لمس برای مکان‌نما، کشیدن برای انتخاب بازه زمانی) و حالت **Pan/Zoom** (بزرگ‌نمایی و جابه‌جایی دو انگشتی).
  - دکمه‌های کلاسیک زوم پرات (`all`، `in`، `out`، `sel`، `bak`) و حرکت به نزدیک‌ترین نقطه عبور از صفر (`Zero crossing`).
  - پخش بخش قابل مشاهده (**Visible**)، بخش انتخاب‌شده (**Selection**) یا کل فایل (**Total**) با خط نشانگر زنده.
- **ویرایش صوت:**
  - برش (`Cut`)، کپی (`Copy`)، جای‌گذاری (`Paste`)، صفر کردن بازه انتخابی (`Set selection to zero`)، استخراج بخش انتخابی (`Extract`) و `Undo / Redo`.
- **برچسب‌گذاری آوایی TextGrid و کیبورد IPA:**
  - نمایش لایه‌های بازه‌ای (`IntervalTier`) و نقطه‌ای (`PointTier`) منطبق بر محور زمان صوت.
  - افزودن و حذف مرزها، افزودن یا حذف لایه‌ها (Tiers) و ویرایش مستقیم برچسب‌ها با **نوار اختصاصی حروف آوایی IPA** (`ə ɪ ɛ æ ɑ ɔ ʊ ʌ ɜ ʃ ʒ θ ð ŋ ɾ ʔ ʰ ː ˈ ˌ tʃ dʒ`).

#### موتور تحلیل آکوستیک و گزارش کیفیت صدا
- **تحلیل زیروبمی (Pitch):** الگوریتم Boersma 1993 به هر دو روش Autocorrelation (`To Pitch (ac)`) و Cross-Correlation (`To Pitch (cc)`) همراه با مسیریابی Viterbi.
- **استخراج فرمنت‌ها (Formant):** روش Burg LPC (`To Formant (burg)`) برای محاسبه فرکانس و پهنای باند فرمنت‌های $F_1\text{–}F_5$.
- **تحلیل طیفی و انرژی:** محاسبه `Spectrogram`، `Spectrum` (همراه با مرکز ثقل طیفی، انحراف معیار و چولگی)، `Ltas`، `Intensity`، `Harmonicity (HNR)`، `PointProcess` و جدول ضرایب `MFCC`.
- **گزارش کامل صدا (`Voice report`):** محاسبه دقیق میانگین/میانه/کمینه/بیشینه $F_0$، تعداد پالس‌ها و دوره‌ها، درصد فریم‌های بی‌واک، شکست‌های صوتی، شاخص‌های **Jitter** و **Shimmer**، و نسبت هارمونیک به نویز (HNR).

#### سنتز صوت و دستکاری PSOLA
- **سنتز:** تولید صوت از فرمول ریاضی (`Create Sound from formula`)، تولید مجموعه هارمونیک (`Tone complex`) و سنتز واکه‌ها (`Create Vowel`) با مدل منبع چاکنایی روزنبرگ و تشدیدگرهای فرمنتی.
- **ادیتور Manipulation:** ویرایش تعاملی منحنی زیرومی (`PitchTier`) با لمس روی صفحه، انتقال گام بر حسب نیم‌پرده (`±1 st`، `±2 st`)، صاف کردن زیرومی، تغییر کشش زمانی (`0.5×` تا `2.0×`) و بازسنتز به روش **TD-PSOLA Overlap-Add**.

#### اسکریپت‌نویسی پرات و خروجی گرافیکی Picture
- **ویرایشگر و مفسر Praat Script:** پشتیبانی از متغیرها، حلقه‌های `for`، شرط‌های `if/else`، توابع فرمولی و روان‌پزشکی صوت (Bark/Mel/Semitones)، دستورات تحلیل خودکار، چاپ گزارش در پنجره Info و دستورهای ترسیم در Picture به همراه قالب‌های آماده.
- **پنجره Picture:** رسم نمودارهای برداری با امکان ذخیره خروجی با کیفیت بالا در فرمت‌های **PNG** و **PDF**.

#### سازگاری کامل فایل‌ها با نسخه دسکتاپ
- **ورودی:** فایل‌های `.wav` (با فرمت‌های 8/16/24/32-bit PCM و 32-bit Float)، فایل‌های `.TextGrid` (هر دو فرمت متنی Long و Short استاندارد `ooTextFile`) و اسکریپت‌های `.praat`.
- **خروجی:** ذخیره استاندارد `.wav` (16-bit PCM)، `.TextGrid`، جداول `.tsv`، گزارش‌های `.txt` و تصاویر `.png` و `.pdf`.

### ۳. راهنمای نصب و شروع سریع
۱. فایل `PraatStudio-v0.2-universal.apk` را به گوشی اندرویدی منتقل کرده و نصب کنید (در صورت نیاز اجازه نصب از منابع ناشناس را فعال کنید).  
۲. هنگام استفاده از دکمه **Record**، دسترسی میکروفون (`RECORD_AUDIO`) را تأیید کنید.  
۳. در صفحه اصلی می‌توانید بلافاصله با **Record Mic** صدای خود را ضبط کنید، با **Open WAV / TextGrid** فایل‌های دسکتاپ پرات را باز کنید، یا با زدن **Load /ɑ i u/ Sample** یک نمونه آماده همراه با TextGrid را برای تست تمام قابلیت‌ها بارگذاری کنید.

---

## Release Notes — v0.2
- Initial Android release of **Praat Studio** (`versionCode = 1`, `versionName = "0.2"`).
- Universal APK containing pure Kotlin/Compose architecture compatible with all Android ABIs.
- Includes live microphone capture, fullscreen Sound & TextGrid editor with IPA strip, Pitch/Formant/Spectrogram/Intensity/HNR/Jitter/Shimmer analysis, TD-PSOLA manipulation, Praat Script runner, and PNG/PDF Picture export.
