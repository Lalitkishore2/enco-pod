# Bluetooth model directory sources

The [directory](https://lalitkishore2.github.io/enco-pod/#models) covers Bluetooth audio devices from India and [other markets](#international-headphones), including older releases. Manufacturer catalogs and manuals establish product names and form factors. They do not guarantee retail availability or support for hardware controls. Colour variants, bundles, wired-only models and headsets that require a proprietary receiver are excluded.

The [directory data](../../android/app/src/main/assets/models.tsv) groups Bluetooth names by brand, type, Android support and optional model notes. Counts include aliases. [Android profiles](../../android/app/src/main/java/dev/encopod/BudWire.kt) and [protocol checks](../COMPATIBILITY.md#android-hardware-controls) determine which settings can appear. **Phone controls** covers shared tools like EQ in compatible players and Find by sound on the selected output. **Battery only** adds a dedicated battery check. **Device settings** describes controls that still need a valid response from the connected model.

## Indian headphones

The [boAt wireless collection](https://www.boat-lifestyle.com/collections/bluetooth-wireless-headphones) includes on-ear and over-ear headphones. Series names alone can be misleading. For example, the [Rockerz 150 Pro](https://www.boat-lifestyle.com/products/rockerz-150-pro-bluetooth-neckband) is a neckband.

### boAt

| Series | Models |
| --- | --- |
| Rockerz 3xx | [Rockerz 370][rockerz-370], [Rockerz 370 Pro][rockerz-370-pro], [Rockerz 371][rockerz-371], [Rockerz 390 V2][rockerz-390-v2] |
| Rockerz 400–419 | [Rockerz 400][rockerz-400], [Rockerz 400 Pro][rockerz-400-pro], [Rockerz 410][rockerz-410], [Rockerz 411][rockerz-411], [Rockerz 412][rockerz-412], [Rockerz 413][rockerz-413], [Rockerz Prime 415][rockerz-prime-415] |
| Rockerz 420–449 | [Rockerz 421][rockerz-421], [Rockerz 421 Gen 2][rockerz-421-gen-2], [Rockerz 425][rockerz-425], [Rockerz 430][rockerz-430], [Rockerz 430 Gen 2][rockerz-430-gen-2], [Rockerz Plus 435][rockerz-plus-435], [Rockerz Plus 440][rockerz-plus-440], [Rockerz Plus 441][rockerz-plus-441], [Rockerz Plus 442][rockerz-plus-442] |
| Rockerz 450–499 | [Rockerz 450][rockerz-450], [Rockerz 450 Pro][rockerz-450-pro], [Rockerz 450R][rockerz-450r], [Rockerz Plus 450 ANC][rockerz-plus-450-anc], [Rockerz 460][rockerz-460], [Rockerz 480][rockerz-480] |
| Rockerz 5xx | [Rockerz 510][rockerz-510], [Rockerz 512 ANC][rockerz-512-anc], [Rockerz 518][rockerz-518], [Rockerz 550][rockerz-550], [Rockerz Plus 550][rockerz-plus-550], [Rockerz Plus 550 ANC][rockerz-plus-550-anc], [Rockerz 551 ANC][rockerz-551-anc], [Rockerz 551 ANC Pro][rockerz-551-anc-pro], [Rockerz 558][rockerz-558], [Rockerz 560][rockerz-560] |
| Rockerz 6xx | [Rockerz 600][rockerz-600], [Rockerz 610][rockerz-610], [Rockerz 650][rockerz-650], [Rockerz 650 Pro][rockerz-650-pro], [Rockerz 660][rockerz-660] |
| Other Rockerz | [Rockerz Trendz][rockerz-trendz], [Rockerz Vibe][rockerz-vibe] |
| Nirvana / Nirvanaa | [Nirvanaa 717 ANC][nirvanaa-717-anc], [Nirvana 751 ANC][nirvana-751-anc], [Nirvanaa 1007ANC][nirvanaa-1007anc], [Nirvana Eutopia][nirvana-eutopia], [Nirvana Eutopia 2 ANC][nirvana-eutopia-2-anc] |
| Kids and gaming | [Rockid Rush][rockid-rush], [Sailor Play][sailor-play], [Immortal 1300][immortal-1300] |

**Search notes.** Keep 717 ANC and 751 ANC in the Nirvana family. boAt also spells the latter [Nirvanaa 751 ANC][nirvanaa-751-anc]. Index [Rockerz 551ANC][rockerz-551anc-product] alongside Rockerz 551 ANC. The [Rockerz 371 specifications][rockerz-371-specifications] describe over-ear Bluetooth headphones despite the page title. Immortal 1300 has a separate Bluetooth mode.

[Named editions][named-editions] can share a search result with their base model. These names do not establish separate Bluetooth devices.

- [Rockerz 450 DC Edition][rockerz-450-dc-edition], [Rockerz 450 Batman DC Edition][rockerz-450-batman-dc-edition], [Rockerz 450 Superman DC Edition][rockerz-450-superman-dc-edition], [Rockerz 450 Wonder Woman DC Edition][rockerz-450-wonder-woman-dc-edition].
- [Rockerz 450 Black Panther Marvel Edition][rockerz-450-black-panther-marvel-edition], [Rockerz 450 Captain America Marvel Edition][rockerz-450-captain-america-marvel-edition], [Rockerz 450 Iron Man][rockerz-450-iron-man].
- [Rockerz 460 Naruto Edition][rockerz-460-naruto-edition], [Rockerz 550 Sunburn Edition][rockerz-550-sunburn-edition], [Rockerz 558 Sunburn Edition][rockerz-558-sunburn-edition], [Rockerz 600 KKR Edition][rockerz-600-kkr-edition].
- [Rockerz 650 DC Edition][rockerz-650-dc-edition], [Rockerz 650 Sunburn Edition][rockerz-650-sunburn-edition], [Rockerz 650 Pro Limited Harry Potter Edition][rockerz-650-pro-limited-harry-potter-edition], [Nirvana Eutopia – Dhruv Kapoor Edition][nirvana-eutopia-dhruv-kapoor-edition].

### Noise

- [Noise One][noise-one], [Noise TWO][noise-two], [Noise Powr][noise-powr].
- [Noise Airwave Max 2, Noise Airwave Max 3, Noise Airwave Max 4, Noise Airwave Max 5, Noise Airwave Max 6, Noise Airwave Max XR][noise-headphones]. The [Airwave Max 3 pairing guide][airwave-max-3-pairing-guide] uses **Noise Three**.
- [Noise Master Buds Max][noise-headphones] is an over-ear model. Noise lists it and Airwave Max 6 with Noise Audio app controls.
- [Noise Jr. Sidekick][noise-jr-sidekick] uses buttons only. [Noise Clutch HP-P01][noise-headphones] supports [Bluetooth mode][bluetooth-mode] alongside its gaming receiver.

### Boult / GoBoult

- [Anchor][anchor], [Fluid X][fluid-x], [Fluid X Pro][fluid-x-pro], [Q][q], [Mustang Q][mustang-q], [Mustang Thunder][mustang-thunder].
- The [GoBoult product index][goboult-product-index] also lists **Ranger**, **Thunder**, **Q2** and **FluidX** under links for over-ear Bluetooth headphones. Those older pages were unavailable. Keep these names separate for review.
- Treat [Mustang Boost][mustang-boost] and [Boost Pro][boost-pro] as provisional search names. The [Boost listing][boost-listing] also identifies the product as Mustang Thunder, so the pages leave the hardware distinction unclear.

### Portronics

- [Muffs A3, Muffs A4, Muffs M2, Muffs M3, Muffs M4, Muffs M5, Muffs M6, Muffs M7, Muffs M8][portronics-headphones]. The catalog confirms both 2.4 GHz and Bluetooth for Muffs A4 and Muffs M7.

### Zebronics

The [wireless headphone catalog][zebronics-headphones] lists these models.

- Zeb Duke, Zeb Duke 2, Zeb Duke 2 Pro, Zeb Duke Plus, Zeb Duke Pro.
- Zeb Paradise 200, Zeb Paradise Neo, Zeb Paradise Neo R, Zeb Paradise Plus.
- Zeb Thunder, Zeb Thunder 200, Zeb Thunder Max, Zeb Thunder Neo, Zeb Thunder Pro.
- Zeb Silencio 100, Zeb Silencio 111, Zeb Silencio 200T.
- Zeb Bang Pro, Zeb Boom (Wireless), Zeb Envy 2, Zeb Envy Pro, Zeb Zoom.

**Earlier models with Bluetooth pairing guides**

- [Zeb Air One][zeb-air-one], [Zeb Aura][zeb-aura], [Zeb Bang][zeb-bang], [Zeb Blast][zeb-blast], [Zeb Disc][zeb-disc], [Zeb Dynamic][zeb-dynamic].
- [Zeb Envy][zeb-envy], [Zeb Fusion][zeb-fusion], [Zeb Neptune][zeb-neptune], [Zeb Paradise][zeb-paradise], [Zeb Smart Plus][zeb-smart-plus].

### Other Indian brands

| Brand | Models |
| --- | --- |
| HAMMER | [Bash, Bash 2.0, Bash Lite, Bash Max, Bash Pro, Bash Vivid, Vibe][hammer-headphones] |
| Leaf | [Leaf Bass, Leaf Bass Pro, Leaf Bass X414][leaf-headphones] |
| Nu Republic | [Starboy, Starboy 3, Starboy 6][nu-republic-headphones] · [Headphone manuals][headphone-manuals] |
| pTron | [Studio][studio], [Studio Classic][studio-classic], [Studio Pixel][studio-pixel], [Studio Pro][studio-pro], [Studio Sports][studio-sports], [Studio Ultima][studio-ultima], [Studio Urban][studio-urban], [Studio Urban V2][studio-urban-v2] |
| Truke | [Aura Bass][aura-bass], [BTG 500][btg-500], [BTG Thunder][btg-thunder] |

## International headphones

Many of these are also sold in India. Regional product names and Bluetooth names can differ. The links below cover additions to the [original Android list](SETTINGS-18.md).

| Brand | Manufacturer catalogs, product pages and support guides |
| --- | --- |
| 1MORE | [SonoFlow HQ20, HQ31 and HQ60](https://usa.1more.com/collections/over-ear-headphones) |
| AKG | [K371-BT](https://global.akg.com/K371-BT.html), [Y500 Wireless](https://global.akg.com/AKG%2BY500%2BWireless.html) |
| Apple | [AirPods Max 1 with Lightning or USB-C and AirPods Max 2](https://support.apple.com/en-us/109525), [Max 2 in India](https://www.apple.com/in/shop/buy-airpods/airpods-max-2) |
| Audio-Technica | [ATH-M20xBT](https://www.audio-technica.com/en-us/ath-m20xbt), [ATH-M50xBT2](https://docs.audio-technica.com/all/ATH-M50xBT2-UM-EN.pdf), [ATH-S220BT](https://docs.audio-technica.com/us/ATH-S220BT-UM-EN.pdf), [ATH-S300BT](https://docs.audio-technica.com/all/ATH-S300BT-UM-EN.pdf), [ATH-SR50BT](https://docs.audio-technica.com/eu/ATH-SR50BT_UM_138901080_V1_EN_web_190124.pdf) |
| Bang & Olufsen | [Beoplay H100, HX and H95](https://www.bang-olufsen.com/en/us/comparison/products?p1=beoplay-h100&p2=beoplay-hx&p3=beoplay-h95&slug=headphones), [Portal](https://www.bang-olufsen.com/en/gb/comparison/products/headphones/beoplay-portal/beoplay-hx/beoplay-h95) |
| Beats | [Studio Pro and Solo 4](https://www.beatsbydre.com/products), [Solo3 Wireless](https://support.apple.com/en-us/102326), [Solo Pro and Studio3 Wireless](https://support.apple.com/guide/beats/control-noise-cancellation-solo-pro-dev3680e9fec/2.3.5/android/7.0) |
| Bose | [Matching QuietComfort and QC names](../../android/app/src/main/java/dev/encopod/BoseProfile.kt), [SoundSport and QuietControl](https://www.bose.com/pressroom/bose_introduces_wireless_qc_noise_cancelling_headphones_and_wireless_sport_headphones) |
| Bowers & Wilkins | [Px7 S2e, Px7 S3, Px8 and Px8 S2](https://www.bowerswilkins.com/en-us/category/over-ear-headphones/) |
| Cambridge Audio | [Melomania P100 and P100 SE pairing](https://b2b.cambridgeaudio.com/usa/en/faqs/p100-p100-se-pairing-guide) |
| Creative | [Zen Hybrid (Gen 2)](https://us.creative.com/p/headphones-headsets/creative-zen-hybrid-gen-2), [Zen Hybrid 2](https://uk.creative.com/p/audio-enthusiasts/creative-zen-hybrid-2), [Zen Hybrid Pro](https://us.creative.com/p/audio-enthusiasts/creative-zen-hybrid-pro) |
| Dyson | [OnTrac](https://www.dyson.in/headphones/ontrac/ontrac-headphones-ceramic-cinnabar) |
| EarFun | [Tune Pro](https://www.myearfun.com/eu/headphones/earfun-tune-pro-hi-res-wireless-headphone-black), [Wave Life](https://shop.myearfun.com/products/earfun-wave-life) |
| Edifier | [W600BT](https://www.edifier.com/global/p/over-ear-on-ear-headphones/w600bt), [W800BT](https://www.edifier.com/us/p/over-ear-on-ear-headphones/w800bt), [Plus](https://www.edifier.com/p/over-ear-on-ear-headphones/w800bt-plus), [W820NB](https://www.edifier.com/p/over-ear-on-ear-headphones/w820nb), [Plus](https://www.edifier.com/global/p/over-ear-on-ear-headphones/w820nb-plus), [W830NB](https://www.edifier.com/p/over-ear-on-ear-headphones/w830nb), [WH950NB](https://www.edifier.com/p/over-ear-on-ear-headphones/wh950nb) |
| Focal | [Bathys and Bathys MG](https://www.focal.com/catalog/headphones/wireless-headphones) |
| Jabra | [Elite 45h and 85h](https://www.jabra.com/-/media/Files/Downloads/Jabra_Elite_range_comparison_chart_051020.pdf), [Evolve2 65, 65 Flex, 75 and 85](https://www.jabra.com/en-in/business/office-headsets) |
| JBL | India [on-ear](https://in.jbl.com/on-ear-headphones), [over-ear](https://in.jbl.com/over-ear-headphones) and [noise cancelling](https://in.jbl.com/NC_Headphones) catalogs. Additional [Live 670NC](https://www.jbl.com/LIVE670NC.html), Tune [500BT](https://www.jbl.com/JBLT500BTWHT.html), [530BT](https://www.jbl.com/TUNE530BT.html), [600BTNC](https://in.jbl.com/JBLT600BTNCBLU.html), [660NC](https://www.jbl.com/TUNE660NC-.html), [670NC](https://www.jbl.com/TUNE670NC.html), [680NC](https://www.jbl.com/TUNE680NC.html), [700BT](https://support.jbl.com/on/demandware.static/-/Sites-masterCatalog_Harman/default/dw9072a950/pdfs/JBL_Tune_700BT_Spec_Sheet_English.pdf), [710BT](https://in.jbl.com/TUNE710BT-.html), [720BT](https://www.jbl.com/TUNE720BT.html), [730BT](https://www.jbl.com/TUNE730BT.html) and [750BTNC](https://in.jbl.com/TUNE750BTNC.html) |
| Logitech | [Zone Vibe 100](https://www.logitech.com/en-in/shop/p/zone-vibe-100-wireless.981-001225), [Zone Vibe Wireless](https://www.logitech.com/en-in/products/headsets/zone-vibe-wireless.html) |
| Marshall | [Major IV](https://www.marshall.com/us/en/product/major-iv), [Major V](https://www.marshall.com/us/en/product/major-v), [Monitor II A.N.C.](https://www.marshall.com/us/en/support/headphones/support-for-monitor-ii-anc), [Monitor III A.N.C.](https://www.marshall.com/us/en/product/monitor-iii-anc) |
| Philips | [TAH4205](https://www.philips.co.in/c-p/TAH4205BK_00/on-ear-wireless-headphones), [TAH6506](https://www.philips.co.in/c-p/TAH6506BK_00/wireless-headphone), [TAH8506](https://www.philips.co.in/c-p/TAH8506BK_00/wireless-headphones) |
| Sennheiser | [ACCENTUM, MOMENTUM, HD 350BT and HD 450BT](https://in.sennheiser-hearing.com/collections/over-ear-headphones), [HD 250BT](https://cdn.sennheiser-hearing.com/product-documents/product-downloads/hd-250bt-refurbished/instruction_manual/Instruction_manual_HD_250BT.pdf), [HD 458BT](https://cdn.sennheiser-hearing.com/product-documents/product-downloads/hd-458bt-refurbished/instruction_manual/Instruction_manual_HD_458BT.pdf), [HDB 630](https://in.sennheiser-hearing.com/collections/audiophile/products/hdb-630) |
| Shure | [AONIC 40](https://www.shure.com/en-US/docs/guide/SBH2240), [AONIC 50](https://www.shure.com/en-US/docs/guide/SBH2350), [Gen 2](https://pubs.shure.com/view/guide/SBH50G2/en-US.pdf) |
| Skullcandy | [Aviator, Crusher, Hesh and Icon ANC](https://www.skullcandy.com/collections/noise-canceling-headphones), [Crusher 720](https://www.skullcandy.com/collections/wireless-wired-bluetooth-headphones), [Crusher Evo](https://www.skullcandy.com/products/crusher-evo-sensory-bass-headphones-with-personal-sound), [Hesh ANC](https://www.skullcandy.com/blogs/product-help/hesh-anc), [Hesh Evo](https://www.skullcandy.com/blogs/product-help/hesh-evo), [Riff Wireless 2](https://www.skullcandy.com/products/riff-wireless-2-on-ear-headphones) |
| Sonos | [Ace](https://www.sonos.com/en-us/shop/sonos-ace) |
| Sony | [India Bluetooth support](https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones), [WH-CH530](https://www.sony.co.in/headphones/products/wh-ch530), [WH-CH730N](https://www.sony.co.in/headphones/products/wh-ch730n). Specifications for [WH-CH400][ch400], [WH-CH500][ch500], [WH-CH510][ch510], [WH-CH710N][ch710n], [WH-H900N][h900n], [WH-H910N][h910n], [WH-XB700][xb700], [WH-XB900N][xb900n] and [WH-XB910N][xb910n] |
| soundcore | [Space and Q headphones](https://www.soundcore.com/collections/over-ear-headphones), [Life 2 Neo](https://www.soundcore.com/au/products/a3033z11), [Life Q10](https://www.soundcore.com/nz/products/life-q10), [Life Q20](https://www.soundcore.com/eu/products/a3025), [Life Q20+](https://www.soundcore.com/products/a3045011) |
| Technics | [EAH-A800](https://us.technics.com/products/technics-noise-cancelling-over-ear-headphones-eah-a800), [EAH-F70N](https://us.technics.com/products/premium-noise-cancelling-headphones-eah-f70n) |
| Xiaomi | [Mi Super Bass Wireless Headphones](https://in.event.mi.com/in/mi-audio) |

## Additional earbuds

- [AirPods generation and charging case guide](https://support.apple.com/en-us/109525) and [Beats Solo Buds and Powerbeats](https://www.beatsbydre.com/products).
- [boAt Airdopes catalog](https://www.boat-lifestyle.com/collections/true-wireless-earbuds), [Airdopes 91](https://www.boat-lifestyle.com/products/airdopes-91-long-playback-earbuds) and [Airdopes 141](https://www.boat-lifestyle.com/products/airdopes-141).
- Noise [Buds N1](https://www.gonoise.com/products/noise-buds-n1-truly-wireless-earbuds), [VS102](https://www.gonoise.com/products/noise-buds-vs102-truly-wireless-bt-earbuds), [VS102 Elite](https://www.gonoise.com/products/noise-buds-vs102-elite-truly-wireless-earbuds) and [VS104](https://www.gonoise.com/products/noise-buds-vs104-truly-wireless-bt-earbuds).
- [Jabra Elite comparison](https://www.jabra.com/-/media/Files/Downloads/Jabra_Elite_range_comparison_chart_051020.pdf), [JBL India](https://in.jbl.com/NC_Headphones) and [Sennheiser India](https://in.sennheiser-hearing.com/collections/wireless-headphones).

[ch400]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-ch400/specifications
[ch500]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-ch500/specifications
[ch510]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-ch510/specifications
[ch710n]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-ch710n/specifications
[h900n]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-h900n/specifications
[h910n]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-h910n/specifications
[xb700]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-xb700/specifications
[xb900n]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-xb900n/specifications
[xb910n]: https://www.sony.co.in/electronics/support/wireless-headphones-bluetooth-headphones/wh-xb910n/specifications

[rockerz-370]: https://www.boat-lifestyle.com/products/rockerz-370
[rockerz-370-pro]: https://www.boat-lifestyle.com/products/boat-rockerz-370-pro-wireless-headphones-with-40-hours-playback-voice-assistant-boat-signature-sound-beast%E2%84%A2%EF%B8%8F-mode
[rockerz-371]: https://support.boat-lifestyle.com/articles/rockerz-wireless/rockerz-371/692d82c05a4ce07718e31aa6
[rockerz-390-v2]: https://www.boat-lifestyle.com/products/rockerz-390-v2
[rockerz-400]: https://www.boat-lifestyle.com/products/rockerz-400
[rockerz-400-pro]: https://www.boat-lifestyle.com/products/rockerz-400-pro-earphone
[rockerz-410]: https://www.boat-lifestyle.com/products/rockerz-410
[rockerz-411]: https://www.boat-lifestyle.com/products/rockerz-411-wireless-headphones
[rockerz-412]: https://www.boat-lifestyle.com/products/boat-rockerz-412-wireless-headphones
[rockerz-413]: https://www.boat-lifestyle.com/products/boat-rockerz-413-wireless-headphones
[rockerz-prime-415]: https://www.boat-lifestyle.com/products/boat-rockerz-prime-415
[rockerz-421]: https://www.boat-lifestyle.com/products/boat-rockerz-421-wireless-headphones
[rockerz-421-gen-2]: https://www.boat-lifestyle.com/products/boat-rockerz-421-gen-2
[rockerz-425]: https://www.boat-lifestyle.com/products/rockerz-425-wireless-bluetooth-headphone
[rockerz-430]: https://www.boat-lifestyle.com/products/rockerz-430-headphone
[rockerz-430-gen-2]: https://www.boat-lifestyle.com/products/boat-rockerz-430-gen-2
[rockerz-plus-435]: https://www.boat-lifestyle.com/products/boat-rockerz-plus-435-bluetooth-headphones
[rockerz-plus-440]: https://www.boat-lifestyle.com/products/boat-rockerz-plus-440
[rockerz-plus-441]: https://www.boat-lifestyle.com/products/boat-rockerz-plus-441-bluetooth-headphones
[rockerz-plus-442]: https://www.boat-lifestyle.com/products/boat-rockerz-plus-442-bluetooth-headphones
[rockerz-450]: https://www.boat-lifestyle.com/products/rockerz-450
[rockerz-450-pro]: https://www.boat-lifestyle.com/products/rockerz-450-pro
[rockerz-450r]: https://www.boat-lifestyle.com/products/rockerz-450r-wireless-bluetooth-headphone
[rockerz-plus-450-anc]: https://www.boat-lifestyle.com/products/boat-rockerz-plus-450-anc
[rockerz-460]: https://www.boat-lifestyle.com/products/boat-rockerz-460-wireless-headphone
[rockerz-480]: https://www.boat-lifestyle.com/products/rockerz-480-wireless-headphone
[rockerz-510]: https://www.boat-lifestyle.com/products/rockerz-510
[rockerz-512-anc]: https://www.boat-lifestyle.com/products/boat-rockerz-512-anc
[rockerz-518]: https://www.boat-lifestyle.com/products/rockerz-518
[rockerz-550]: https://www.boat-lifestyle.com/products/rockerz-550
[rockerz-plus-550]: https://www.boat-lifestyle.com/products/boat-rockerz-plus-550
[rockerz-plus-550-anc]: https://www.boat-lifestyle.com/products/rockerz-plus-550-anc
[rockerz-551-anc]: https://support.boat-lifestyle.com/articles/rockerz-wireless/rockerz-551-anc/6603bb4e28b2c87c88c996f4
[rockerz-551-anc-pro]: https://www.boat-lifestyle.com/products/rockerz-551-anc-pro-wireless-headphone
[rockerz-558]: https://www.boat-lifestyle.com/products/rockerz-558-wireless-headphone
[rockerz-560]: https://www.boat-lifestyle.com/products/rockerz-560
[rockerz-600]: https://www.boat-lifestyle.com/products/rockerz-600
[rockerz-610]: https://www.boat-lifestyle.com/products/rockerz-610
[rockerz-650]: https://www.boat-lifestyle.com/products/rockerz-650-wireless-headphone
[rockerz-650-pro]: https://www.boat-lifestyle.com/products/rockerz-650-pro
[rockerz-660]: https://support.boat-lifestyle.com/articles/rockerz-wireless/rockerz-660/621cbe1d2b115f64864d7ee8
[rockerz-trendz]: https://www.boat-lifestyle.com/products/rockerz-trendz-wireless-headphones
[rockerz-vibe]: https://www.boat-lifestyle.com/products/boat-rockerz-vibe
[nirvanaa-717-anc]: https://www.boat-lifestyle.com/products/nirvana-717-anc
[nirvana-751-anc]: https://www.boat-lifestyle.com/products/nirvana-751-anc-headphone
[nirvanaa-1007anc]: https://www.boat-lifestyle.com/products/nirvana-1007-anc
[nirvana-eutopia]: https://www.boat-lifestyle.com/products/nirvana-eutopia-headphone
[nirvana-eutopia-2-anc]: https://www.boat-lifestyle.com/products/nirvana-eutopia-2-anc
[rockid-rush]: https://www.boat-lifestyle.com/products/rockid-rush-kids-bluetooth-headphone
[sailor-play]: https://www.boat-lifestyle.com/products/boat-sailor-play
[immortal-1300]: https://www.boat-lifestyle.com/products/boat-immortal-1300
[nirvanaa-751-anc]: https://support.boat-lifestyle.com/articles/rockerz-wireless/nirvanaa-751-anc/628f1c0401ef644b8d137bed
[rockerz-551anc-product]: https://www.boat-lifestyle.com/products/rockerz-551-anc-noise-cancelling-headphone
[rockerz-371-specifications]: https://www.boat-lifestyle.com/products/boat-rockerz-371
[named-editions]: https://www.boat-lifestyle.com/collections/limited-editions-headphones
[rockerz-450-dc-edition]: https://www.boat-lifestyle.com/products/rockerz-450-dc-edition-wireless-headphone
[rockerz-450-batman-dc-edition]: https://www.boat-lifestyle.com/products/rockerz-450-batman-edition
[rockerz-450-superman-dc-edition]: https://www.boat-lifestyle.com/products/rockerz-450-superman-edition
[rockerz-450-wonder-woman-dc-edition]: https://www.boat-lifestyle.com/products/rockerz-450-wonder-woman-dc-edition
[rockerz-450-black-panther-marvel-edition]: https://www.boat-lifestyle.com/products/450-black-panther
[rockerz-450-captain-america-marvel-edition]: https://www.boat-lifestyle.com/products/450-captain-america
[rockerz-450-iron-man]: https://www.boat-lifestyle.com/products/rockerz-450-iron-man-bluetooth-headphone
[rockerz-460-naruto-edition]: https://www.boat-lifestyle.com/products/boat-rockerz-460-wireless-headphone-naruto-series
[rockerz-550-sunburn-edition]: https://www.boat-lifestyle.com/products/boat-rockerz-550-sunburn-edition
[rockerz-558-sunburn-edition]: https://www.boat-lifestyle.com/products/rockerz-558-sunburn-edition-wireless-headphone
[rockerz-600-kkr-edition]: https://www.boat-lifestyle.com/products/rockerz-600-kkr-edition
[rockerz-650-dc-edition]: https://www.boat-lifestyle.com/products/boat-rockerz-650-dc-edition-earbuds
[rockerz-650-sunburn-edition]: https://www.boat-lifestyle.com/products/boat-rockerz-650-sunburn-edition
[rockerz-650-pro-limited-harry-potter-edition]: https://www.boat-lifestyle.com/products/boat-rockerz-650-pro-harry-potter-edition
[nirvana-eutopia-dhruv-kapoor-edition]: https://www.boat-lifestyle.com/products/boat-nirvana-eutopia-dhruv-kapoor-edition
[noise-one]: https://support.gonoise.com/support/solutions/articles/47001166457-i-am-unable-to-pair-my-device
[noise-two]: https://www.gonoise.com/products/noise-two-wireless-headphone
[noise-powr]: https://support.gonoise.com/support/solutions/articles/47001203578-how-to-connect-two-devices-simultaneously-noise-powr-wireless-headphone
[noise-headphones]: https://www.gonoise.com/collections/wireless-headphones
[airwave-max-3-pairing-guide]: https://www.gonoise.com/products/noise-airwave-max-three-wireless-headphone
[noise-jr-sidekick]: https://support.gonoise.com/support/solutions/articles/47001309467--before-you-start-all-connectivity-issues-jr-sidekick
[bluetooth-mode]: https://support.gonoise.com/support/solutions/articles/47001304142-headset-does-not-appear-in-the-phone-s-bluetooth-list-noise-clutch
[anchor]: https://goboult.co.in/products/probass-anchor-over-ear-bluetooth-headphone-with-mic
[fluid-x]: https://goboult.co.in/products/fluid-x
[fluid-x-pro]: https://goboult.co.in/products/fluid-x-pro
[q]: https://goboult.co.in/products/q
[mustang-q]: https://goboult.co.in/products/mustang-q
[mustang-thunder]: https://goboult.co.in/products/mustang-thunder
[goboult-product-index]: https://goboult.co.in/pages/avada-sitemap-products
[mustang-boost]: https://goboult.co.in/products/mustang-official-collab-boost-cus-prebook-pass
[boost-pro]: https://goboult.co.in/products/boost-pro-pb-prebook-pass
[boost-listing]: https://goboult.co.in/products/mustang%C2%AE-official-collab-boost-2
[portronics-headphones]: https://www.portronics.com/collections/wireless-headphones
[zebronics-headphones]: https://zebronics.com/collections/all/wireless-headphones
[zeb-air-one]: https://support.zebronics.com/faqs/7184/h-zeb-bluetooth-headphone-air-one
[zeb-aura]: https://support.zebronics.com/faqs/9725/h-zebronics-bluetooth-headphone-with-mic-aura
[zeb-bang]: https://support.zebronics.com/faqs/13176/h-zebronics-bluetooth-headphone-with-mic-bang
[zeb-blast]: https://support.zebronics.com/faqs/59269/h-zebronics-bluetooth-headphone-with-mic-blast-black
[zeb-disc]: https://support.zebronics.com/faqs/10324/h-zeb-bluetooth-headphone-disc
[zeb-dynamic]: https://support.zebronics.com/faqs/14278/h-zebronics-bluetooth-headphone-with-mic-dynamic
[zeb-envy]: https://support.zebronics.com/faqs/13175/h-zebronics-bluetooth-headphone-with-mic-envy
[zeb-fusion]: https://support.zebronics.com/faqs/5410/h-zeb-bluetooth-headphone-with-mic-vol-fusion
[zeb-neptune]: https://support.zebronics.com/faqs/9852/h-zeb-bluetooth-headphone-neptune
[zeb-paradise]: https://support.zebronics.com/faqs/13917/h-zeb-bluetooth-headphone-paradise
[zeb-smart-plus]: https://support.zebronics.com/faqs/11674/h-zebronics-bluetooth-headphone-smart-plus
[hammer-headphones]: https://hammeronline.in/collections/headphones
[leaf-headphones]: https://www.leafstudios.in/collections/wireless-headphones
[nu-republic-headphones]: https://www.nurepublic.co/collections/headphones
[headphone-manuals]: https://www.nurepublic.co/pages/user-manuals
[studio]: https://ptron.in/products/ptron-studio-w-60hrs-playtime-wireless-over-ear-headphones-with-hd-mic-immersive-sound-40mm-drivers-bt5-4-dual-device-pairing-3-5mm-aux-port-tf-card-slot-type-c-fast-charging-jet-black
[studio-classic]: https://ptron.in/products/ptron-studio-classic-over-ear-wireless-headphones-bluetooth-5-0-hi-fi-sound-with-bass-20hrs-playback-ergonomic-foldable-wireless-headset-soft-cushions-tf-card-slot-aux-port-black
[studio-pixel]: https://ptron.in/products/ptron-studio-pixel-over-ear-gaming-bt-headset-black
[studio-pro]: https://ptron.in/products/ptron-studio-pro-over-ear-bt5-3-headphones-black
[studio-sports]: https://ptron.in/products/ptron-studio-sports-wireless-bt-gaming-over-ear-headphones-30ms-low-latency-for-thrilling-gaming-experience-rgb-lights-boom-hd-mic-w-ai-enc-60hr-playtime-punchy-sound-type-c-fast-charging-black
[studio-ultima]: https://ptron.in/products/ptron-studio-ultima-35db-anc-hybrid-active-noise-cancelling-over-ear-headphones-70hrs-playtime-punchy-bass-hd-mic-bluetooth-5-3-voice-assistant-type-c-fast-charging-black
[studio-urban]: https://ptron.in/products/ptron-studio-urban-35db-active-noise-cancellation-bluetooth-wireless-over-ear-headphones-with-mic-72hrs-playtime-40mm-bass-drivers-trutalk-ai-enc-calls-40ms-low-latency-gaming-foldable-cups-black
[studio-urban-v2]: https://ptron.in/products/ptron-studio-urban-v2-40db-anc-wireless-over-ear-headphones-65hrs-playtime-40mm-bass-drivers-trutalk-ai-enc-calls-custom-eq-3-5mm-aux-bluetooth-v6-0-dual-device-pairing-type-c-charging-onyx
[aura-bass]: https://www.truke.in/product/768cb687-3157-47b8-93ee-ff276f4dfc0f
[btg-500]: https://www.truke.in/product/183585ac8f7e61726305034
[btg-thunder]: https://www.truke.in/product/11703ae7-7033-406f-8030-a57ff1b0290b
