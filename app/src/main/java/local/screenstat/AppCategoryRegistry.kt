package local.screenstat

import local.screenstat.ui.Category

/** Exact, case-sensitive package names. Increment VERSION when updating assignments.
 * Verified against https://raw.githubusercontent.com/LawnchairLauncher/lawnicons/663de7a387b6d0cc593555c9656942d756b766a1/app/assets/appfilter.xml
 * Only the package identifiers are used. No launcher assets are bundled.
 */
internal object AppCategoryRegistry {
    const val VERSION = 1

    val entries: Map<String, Category> = buildMap {
        fun register(pkg: String, category: Category) {
            check(put(pkg, category) == null) { "Duplicate package: $pkg" }
        }

        // MEDIA
        register("au.com.shiftyjelly.pocketcasts", Category.MEDIA) // Pocket Casts
        register("com.aimp.player", Category.MEDIA) // AIMP
        register("com.amazon.avod.thirdpartyclient", Category.MEDIA) // Amazon Prime Video
        register("com.amazon.mp3", Category.MEDIA) // Amazon Music
        register("com.apple.android.music", Category.MEDIA) // Apple Music
        register("com.aspiro.tidal", Category.MEDIA) // TIDAL
        register("com.audible.application", Category.MEDIA) // Audible
        register("com.bambuna.podcastaddict", Category.MEDIA) // Podcast Addict
        register("com.crunchyroll.crunchyroid", Category.MEDIA) // Crunchyroll
        register("com.disney.disneyplus", Category.MEDIA) // Disney+
        register("com.google.android.apps.youtube.kids", Category.MEDIA) // YouTube Kids
        register("com.google.android.apps.youtube.music", Category.MEDIA) // YouTube Music
        register("com.google.android.videos", Category.MEDIA) // Google TV
        register("com.google.android.youtube", Category.MEDIA) // YouTube
        register("com.hulu.plus", Category.MEDIA) // Hulu
        register("com.jio.media.jiobeats", Category.MEDIA) // JioSaavn
        register("com.maxmpz.audioplayer", Category.MEDIA) // Poweramp Music Player
        register("com.mxtech.videoplayer.ad", Category.MEDIA) // MX Player
        register("com.netflix.mediaclient", Category.MEDIA) // Netflix
        register("com.pandora.android", Category.MEDIA) // Pandora
        register("com.plexapp.android", Category.MEDIA) // Plex
        register("com.shazam.android", Category.MEDIA) // Shazam
        register("com.soundcloud.android", Category.MEDIA) // SoundCloud
        register("com.spotify.music", Category.MEDIA) // Spotify
        register("deezer.android.app", Category.MEDIA) // Deezer
        register("org.videolan.vlc", Category.MEDIA) // VLC
        register("ru.kinopoisk", Category.MEDIA) // Кинопоиск
        register("ru.more.play", Category.MEDIA) // Окко
        register("ru.rutube.app", Category.MEDIA) // RUTUBE
        register("ru.yandex.music", Category.MEDIA) // Яндекс Музыка
        register("tv.twitch.android.app", Category.MEDIA) // Twitch

        // CHAT
        register("com.discord", Category.CHAT) // Discord
        register("com.facebook.orca", Category.CHAT) // Messenger
        register("com.google.android.apps.dynamite", Category.CHAT) // Google Chat
        register("com.google.android.apps.messaging", Category.CHAT) // Google Messages
        register("com.google.android.apps.tachyon", Category.CHAT) // Google Meet
        register("com.google.android.dialer", Category.CHAT) // Phone
        register("com.google.android.gm", Category.CHAT) // Gmail
        register("com.kakao.talk", Category.CHAT) // KakaoTalk
        register("com.microsoft.office.outlook", Category.CHAT) // Microsoft Outlook
        register("com.microsoft.teams", Category.CHAT) // Microsoft Teams
        register("com.readdle.spark", Category.CHAT) // Spark Mail
        register("com.samsung.android.messaging", Category.CHAT) // Samsung Messages
        register("com.Slack", Category.CHAT) // Slack
        register("com.snapchat.android", Category.CHAT) // Snapchat
        register("com.tencent.mm", Category.CHAT) // WeChat
        register("com.viber.voip", Category.CHAT) // Viber
        register("com.vk.im", Category.CHAT) // VK Мессенджер
        register("com.whatsapp", Category.CHAT) // WhatsApp
        register("com.whatsapp.w4b", Category.CHAT) // WhatsApp Business
        register("im.vector.app", Category.CHAT) // Element
        register("jp.naver.line.android", Category.CHAT) // LINE
        register("me.bluemail.mail", Category.CHAT) // BlueMail
        register("org.telegram.messenger", Category.CHAT) // Telegram
        register("org.telegram.messenger.web", Category.CHAT) // Telegram
        register("org.thoughtcrime.securesms", Category.CHAT) // Signal
        register("org.thunderdog.challegram", Category.CHAT) // Telegram X
        register("ru.mail.mailapp", Category.CHAT) // Mail
        register("ru.ok.messages", Category.CHAT) // ТамТам
        register("ru.oneme.app", Category.CHAT) // MAX Messenger
        register("ru.yandex.mail", Category.CHAT) // Яндекс Почта
        register("ru.yandex.telemost", Category.CHAT) // Яндекс.Телемост
        register("us.zoom.videomeetings", Category.CHAT) // Zoom

        // SOCIAL
        register("com.bereal.ft", Category.SOCIAL) // BeReal.
        register("com.douban.frodo", Category.SOCIAL) // 豆瓣
        register("com.facebook.katana", Category.SOCIAL) // Facebook
        register("com.facebook.lite", Category.SOCIAL) // Facebook Lite
        register("com.google.android.apps.blogger", Category.SOCIAL) // Blogger
        register("com.instagram.android", Category.SOCIAL) // Instagram
        register("com.instagram.barcelona", Category.SOCIAL) // Threads
        register("com.instagram.lite", Category.SOCIAL) // Instagram Lite
        register("com.linkedin.android", Category.SOCIAL) // LinkedIn
        register("com.medium.reader", Category.SOCIAL) // Medium
        register("com.pinterest", Category.SOCIAL) // Pinterest
        register("com.quora.android", Category.SOCIAL) // Quora
        register("com.reddit.frontpage", Category.SOCIAL) // Reddit
        register("com.sina.weibo", Category.SOCIAL) // 微博
        register("com.ss.android.ugc.trill", Category.SOCIAL) // TikTok
        register("com.tumblr", Category.SOCIAL) // Tumblr
        register("com.twitter.android", Category.SOCIAL) // X
        register("com.vkontakte.android", Category.SOCIAL) // ВКонтакте
        register("com.xingin.xhs", Category.SOCIAL) // 小红书
        register("com.zhihu.android", Category.SOCIAL) // 知乎
        register("com.zhiliaoapp.musically", Category.SOCIAL) // TikTok
        register("com.zhiliaoapp.musically.go", Category.SOCIAL) // TikTok Lite
        register("org.joinmastodon.android", Category.SOCIAL) // Mastodon
        register("ru.cmtt.dtf", Category.SOCIAL) // DTF
        register("ru.fourpda.client", Category.SOCIAL) // 4PDA
        register("ru.ok.android", Category.SOCIAL) // ОК
        register("ru.zen.android", Category.SOCIAL) // Дзен
        register("xyz.blueskyweb.app", Category.SOCIAL) // Bluesky

        // GAMES
        register("com.activision.callofduty.shooter", Category.GAMES) // Call of Duty
        register("com.axlebolt.standoff2", Category.GAMES) // Standoff 2
        register("com.chess", Category.GAMES) // Chess
        register("com.chucklefish.stardewvalley", Category.GAMES) // Stardew Valley
        register("com.dts.freefiremax", Category.GAMES) // Free Fire MAX
        register("com.dts.freefireth", Category.GAMES) // Free Fire
        register("com.ea.game.pvz2_row", Category.GAMES) // Plants Vs Zombies 2
        register("com.ea.gp.fifamobile", Category.GAMES) // EA SPORTS FC
        register("com.epicgames.fortnite", Category.GAMES) // Fortnite
        register("com.fingersoft.hcr2", Category.GAMES) // Hill Climb Racing 2
        register("com.fingersoft.hillclimb", Category.GAMES) // Hill Climb Racing
        register("com.gameloft.android.ANMP.GloftA8HM", Category.GAMES) // Asphalt 8: Airborne
        register("com.gameloft.android.ANMP.GloftA9HM", Category.GAMES) // Asphalt Legends
        register("com.halfbrick.jetpackjoyride", Category.GAMES) // Jetpack Joyride
        register("com.HoYoverse.hkrpgoversea", Category.GAMES) // 崩坏：星穹铁道
        register("com.HoYoverse.Nap", Category.GAMES) // 绝区零
        register("com.imangi.templerun", Category.GAMES) // Temple Run
        register("com.imangi.templerun2", Category.GAMES) // Temple Run 2
        register("com.innersloth.spacemafia", Category.GAMES) // Among Us
        register("com.kiloo.subwaysurf", Category.GAMES) // Subway Surfers
        register("com.king.candycrushsaga", Category.GAMES) // Candy Crush Saga
        register("com.mediocre.smashhit", Category.GAMES) // Smash Hit
        register("com.miHoYo.GenshinImpact", Category.GAMES) // Genshin Impact
        register("com.mojang.minecraftpe", Category.GAMES) // Minecraft
        register("com.nekki.shadowfight", Category.GAMES) // Shadow Fight 2
        register("com.nianticlabs.pokemongo", Category.GAMES) // Pokémon GO
        register("com.nintendo.zara", Category.GAMES) // Super Mario Run
        register("com.playrix.gardenscapes", Category.GAMES) // Gardenscapes
        register("com.playrix.homescapes", Category.GAMES) // Homescapes
        register("com.riotgames.league.wildrift", Category.GAMES) // League of Legends: Wild Rift
        register("com.roblox.client", Category.GAMES) // Roblox
        register("com.rovio.baba", Category.GAMES) // Angry Birds 2
        register("com.supercell.boombeach", Category.GAMES) // Boom Beach
        register("com.supercell.brawlstars", Category.GAMES) // Brawl Stars
        register("com.supercell.clashofclans", Category.GAMES) // Clash Of Clans
        register("com.supercell.clashroyale", Category.GAMES) // Clash Royale
        register("com.supercell.hayday", Category.GAMES) // Hay Day
        register("com.tencent.ig", Category.GAMES) // PUBG
        register("com.ustwo.monumentvalley", Category.GAMES) // Monument Valley

        // WEB
        register("com.android.chrome", Category.WEB) // Google Chrome
        register("com.brave.browser", Category.WEB) // Brave
        register("com.chrome.beta", Category.WEB) // Google Chrome Beta
        register("com.duckduckgo.mobile.android", Category.WEB) // DuckDuckGo
        register("com.heytap.browser", Category.WEB) // Internet Browser
        register("com.kiwibrowser.browser", Category.WEB) // Kiwi Browser
        register("com.mi.globalbrowser", Category.WEB) // Mi Browser
        register("com.microsoft.emmx", Category.WEB) // Microsoft Edge
        register("com.opera.browser", Category.WEB) // Opera
        register("com.opera.gx", Category.WEB) // Opera GX
        register("com.opera.mini.native", Category.WEB) // Opera Mini
        register("com.sec.android.app.sbrowser", Category.WEB) // Samsung Internet Browser
        register("com.UCMobile.intl", Category.WEB) // UC Browser
        register("com.vivaldi.browser", Category.WEB) // Vivaldi
        register("com.yandex.browser", Category.WEB) // Яндекс Браузер
        register("com.yandex.browser.lite", Category.WEB) // Яндекс Браузер Лайт
        register("mark.via.gp", Category.WEB) // Via Browser
        register("org.chromium.chrome", Category.WEB) // Chromium
        register("org.mozilla.fenix", Category.WEB) // Firefox Nightly
        register("org.mozilla.firefox", Category.WEB) // Firefox
        register("org.mozilla.focus", Category.WEB) // Firefox Focus

        // WORK
        register("cn.wps.moffice_eng", Category.WORK) // WPS Office
        register("com.adobe.reader", Category.WORK) // Adobe Acrobat Reader
        register("com.amazon.kindle", Category.WORK) // Amazon Kindle
        register("com.asana.app", Category.WORK) // Asana
        register("com.atlassian.android.jira.core", Category.WORK) // Jira
        register("com.deepl.mobiletranslator", Category.WORK) // DeepL
        register("com.dropbox.android", Category.WORK) // Dropbox
        register("com.duolingo", Category.WORK) // Duolingo
        register("com.evernote", Category.WORK) // Evernote
        register("com.github.android", Category.WORK) // GitHub
        register("com.google.android.apps.bard", Category.WORK) // Google Gemini
        register("com.google.android.apps.books", Category.WORK) // Google Play Books
        register("com.google.android.apps.classroom", Category.WORK) // Google Classroom
        register("com.google.android.apps.docs", Category.WORK) // Google Drive
        register("com.google.android.apps.docs.editors.docs", Category.WORK) // Google Docs
        register("com.google.android.apps.docs.editors.sheets", Category.WORK) // Google Sheets
        register("com.google.android.apps.docs.editors.slides", Category.WORK) // Google Slides
        register("com.google.android.apps.tasks", Category.WORK) // Google Tasks
        register("com.google.android.apps.translate", Category.WORK) // Google Translate
        register("com.google.android.calendar", Category.WORK) // Google Calendar
        register("com.google.android.keep", Category.WORK) // Google Keep
        register("com.ichi2.anki", Category.WORK) // AnkiDroid
        register("com.memrise.android.memrisecompanion", Category.WORK) // Memrise
        register("com.microsoft.office.excel", Category.WORK) // Microsoft Excel
        register("com.microsoft.office.officehubrow", Category.WORK) // Microsoft 365 Copilot
        register("com.microsoft.office.onenote", Category.WORK) // Microsoft OneNote
        register("com.microsoft.office.powerpoint", Category.WORK) // Microsoft PowerPoint
        register("com.microsoft.office.word", Category.WORK) // Microsoft Word
        register("com.microsoft.skydrive", Category.WORK) // Microsoft OneDrive
        register("com.microsoft.todos", Category.WORK) // Microsoft To Do
        register("com.openai.chatgpt", Category.WORK) // ChatGPT
        register("com.quizlet.quizletandroid", Category.WORK) // Quizlet
        register("com.ticktick.task", Category.WORK) // TickTick
        register("com.todoist", Category.WORK) // Todoist
        register("com.trello", Category.WORK) // Trello
        register("com.udemy.android", Category.WORK) // Udemy
        register("md.obsidian", Category.WORK) // Obsidian
        register("notion.id", Category.WORK) // Notion
        register("org.coursera.android", Category.WORK) // Coursera
        register("org.khanacademy.android", Category.WORK) // Khan Academy
        register("org.wikipedia", Category.WORK) // Wikipedia
        register("ru.hh.android", Category.WORK) // HH
        register("ru.iiec.jvdroid", Category.WORK) // Jvdroid
        register("ru.iiec.pydroid3", Category.WORK) // Pydroid 3
        register("ru.yandex.disk", Category.WORK) // Яндекс Диск
        register("ru.yandex.translate", Category.WORK) // Яндекс Переводчик

        // SHOPPING
        register("com.alibaba.aliexpresshd", Category.SHOPPING) // AliExpress
        register("com.alibaba.intl.android.apps.poseidon", Category.SHOPPING) // Alibaba.com
        register("com.amazon.mShop.android.shopping", Category.SHOPPING) // Amazon Shopping
        register("com.android.vending", Category.SHOPPING) // Google Play Store
        register("com.avito.android", Category.SHOPPING) // Авито
        register("com.bestbuy.android", Category.SHOPPING) // Best Buy
        register("com.contextlogic.wish", Category.SHOPPING) // Wish
        register("com.ebay.mobile", Category.SHOPPING) // eBay
        register("com.einnovation.temu", Category.SHOPPING) // Temu
        register("com.etsy.android", Category.SHOPPING) // Etsy
        register("com.flipkart.android", Category.SHOPPING) // Flipkart
        register("com.lazada.android", Category.SHOPPING) // Lazada
        register("com.shopee.id", Category.SHOPPING) // Shopee
        register("com.shopify.arrive", Category.SHOPPING) // Shop
        register("com.target.ui", Category.SHOPPING) // Target
        register("com.walmart.android", Category.SHOPPING) // Walmart
        register("com.wildberries.ru", Category.SHOPPING) // Wildberries
        register("com.yandex.lavka", Category.SHOPPING) // Я.Лавка
        register("com.zzkko", Category.SHOPPING) // SHEIN
        register("ru.aliexpress.buyer", Category.SHOPPING) // AliExpress
        register("ru.beru.android", Category.SHOPPING) // Яндекс Маркет
        register("ru.bestprice.fixprice", Category.SHOPPING) // FixPrice
        register("ru.chitaigorod.mobile", Category.SHOPPING) // Читай-город
        register("ru.citilink", Category.SHOPPING) // Ситилинк
        register("ru.dns.shop.android", Category.SHOPPING) // DNS
        register("ru.dodopizza.app", Category.SHOPPING) // Dodo Pizza
        register("ru.foodfox.client", Category.SHOPPING) // Яндекс Еда
        register("ru.mvm.eldo", Category.SHOPPING) // Эльдорадо
        register("ru.myspar", Category.SHOPPING) // SPAR
        register("ru.ozon.app.android", Category.SHOPPING) // OZON
        register("ru.sportmaster.app", Category.SHOPPING) // Спортмастер
        register("ru.vk.store", Category.SHOPPING) // RuStore

        // NAVIGATION
        register("app.organicmaps", Category.NAVIGATION) // Organic Maps
        register("com.google.android.apps.maps", Category.NAVIGATION) // Google Maps
        register("com.google.android.apps.mapslite", Category.NAVIGATION) // Google Maps Go
        register("com.google.android.projection.gearhead", Category.NAVIGATION) // Android Auto
        register("com.google.earth", Category.NAVIGATION) // Google Earth
        register("com.grabtaxi.passenger", Category.NAVIGATION) // Grab
        register("com.here.app.maps", Category.NAVIGATION) // HERE WeGo
        register("com.mapswithme.maps.pro", Category.NAVIGATION) // MAPS.ME
        register("com.sygic.aura", Category.NAVIGATION) // Sygic
        register("com.taxis99", Category.NAVIGATION) // 99
        register("com.tranzmate", Category.NAVIGATION) // Moovit
        register("com.ubercab", Category.NAVIGATION) // Uber
        register("com.waze", Category.NAVIGATION) // Waze
        register("ee.mtakso.client", Category.NAVIGATION) // Bolt
        register("me.lyft.android", Category.NAVIGATION) // Lyft
        register("net.osmand", Category.NAVIGATION) // OsmAnd
        register("net.osmand.plus", Category.NAVIGATION) // OsmAnd+
        register("ru.belkacar.belkacar", Category.NAVIGATION) // BelkaCar
        register("ru.dublgis.dgismobile", Category.NAVIGATION) // 2ГИС
        register("ru.urentbike.app", Category.NAVIGATION) // Юрент
        register("ru.yandex.metro", Category.NAVIGATION) // Яндекс Метро
        register("ru.yandex.rasp", Category.NAVIGATION) // Яндекс.Электрички
        register("ru.yandex.taxi", Category.NAVIGATION) // Яндекс Go
        register("ru.yandex.yandexmaps", Category.NAVIGATION) // Яндекс Карты
        register("ru.yandex.yandexnavi", Category.NAVIGATION) // Яндекс Навигатор

        // PHOTO
        register("com.adobe.lrmobile", Category.PHOTO) // Lightroom
        register("com.adobe.premiererush.videoeditor", Category.PHOTO) // Adobe Premiere Rush
        register("com.adobe.psmobile", Category.PHOTO) // Photoshop Express
        register("com.adobe.scan.android", Category.PHOTO) // Adobe Scan
        register("com.android.camera", Category.PHOTO) // Camera
        register("com.android.camera2", Category.PHOTO) // Camera
        register("com.camerasideas.instashot", Category.PHOTO) // InShot
        register("com.canva.editor", Category.PHOTO) // Canva
        register("com.cyberlink.powerdirector.DRA140225_01", Category.PHOTO) // PowerDirector
        register("com.frontrow.vlog", Category.PHOTO) // VN
        register("com.google.android.apps.photos", Category.PHOTO) // Google Photos
        register("com.google.android.apps.photosgo", Category.PHOTO) // Google Gallery
        register("com.google.android.GoogleCamera", Category.PHOTO) // Google Camera
        register("com.gopro.smarty", Category.PHOTO) // Quik
        register("com.lemon.lvoverseas", Category.PHOTO) // CapCut
        register("com.miui.gallery", Category.PHOTO) // Gallery
        register("com.nexstreaming.app.kinemasterfree", Category.PHOTO) // KineMaster
        register("com.niksoftware.snapseed", Category.PHOTO) // Snapseed
        register("com.photoroom.app", Category.PHOTO) // Photoroom
        register("com.picsart.studio", Category.PHOTO) // Picsart
        register("com.sec.android.app.camera", Category.PHOTO) // Camera
        register("com.sec.android.gallery3d", Category.PHOTO) // Samsung Gallery
        register("com.simplemobiletools.gallery.pro", Category.PHOTO) // Simple Gallery Pro
        register("com.vsco.cam", Category.PHOTO) // VSCO
        register("net.sourceforge.opencamera", Category.PHOTO) // Open Camera
        register("org.fossify.gallery", Category.PHOTO) // Fossify Gallery
        register("ru.tech.imageresizershrinker", Category.PHOTO) // Image Toolbox

        // SYSTEM
        register("com.android.calculator2", Category.SYSTEM) // Calculator
        register("com.android.contacts", Category.SYSTEM) // Phone
        register("com.android.deskclock", Category.SYSTEM) // Clock
        register("com.android.documentsui", Category.SYSTEM) // Files
        register("com.android.providers.downloads.ui", Category.SYSTEM) // Downloads
        register("com.android.settings", Category.SYSTEM) // Settings
        register("com.android.systemui", Category.SYSTEM) // Android System UI
        register("com.google.android.apps.wellbeing", Category.SYSTEM) // Digital Wellbeing
        register("com.google.android.calculator", Category.SYSTEM) // Calculator
        register("com.google.android.contacts", Category.SYSTEM) // Google Contacts
        register("com.google.android.deskclock", Category.SYSTEM) // Clock
        register("com.google.android.documentsui", Category.SYSTEM) // Files
        register("com.google.android.inputmethod.latin", Category.SYSTEM) // Gboard
        register("com.miui.securitycenter", Category.SYSTEM) // HyperOS Security Manager
        register("com.samsung.android.contacts", Category.SYSTEM) // Samsung Contacts
        register("com.sec.android.app.clockpackage", Category.SYSTEM) // Clock

        // Additional OS packages verified using pm list packages -s on realme RMX3850.
        register("android", Category.SYSTEM)
        register("com.android.launcher", Category.SYSTEM)
        register("com.android.permissioncontroller", Category.SYSTEM)
        register("com.coloros.digitalwellbeing", Category.SYSTEM)
        register("com.realme.wellbeing", Category.SYSTEM)
    }
}
