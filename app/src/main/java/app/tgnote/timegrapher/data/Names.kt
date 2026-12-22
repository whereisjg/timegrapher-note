package app.tgnote.timegrapher.data

import java.text.Normalizer
import java.util.Locale

// How brands and models are typed in Korean, Japanese and Chinese: used for the search only, never shown.

/** lower case, one form of each letter, hyphens and middle dots dropped */
internal fun searchable(t: String): String = Normalizer.normalize(t, Normalizer.Form.NFKC).lowercase(Locale.ROOT).replace(Regex("[-・·']"), "").replace(Regex("\\s+"), " ")

internal val BRANDS = mapOf(
    "Hamilton" to "해밀턴 해밀톤 ハミルトン 汉米尔顿", "Tudor" to "튜더 튜도르 チューダー チュードル 帝舵", "Rolex" to "롤렉스 로렉스 ロレックス 劳力士", "Omega" to "오메가 オメガ 欧米茄",
    "Seiko" to "세이코 セイコー 精工", "Grand Seiko" to "그랜드 그랜드세이코 グランドセイコー 冠蓝狮", "Orient" to "오리엔트 オリエント 东方双狮", "Citizen" to "시티즌 シチズン 西铁城", "Tissot" to "티쏘 티소 ティソ 天梭",
    "Longines" to "론진 ロンジン 浪琴", "Nomos" to "노모스 ノモス 诺莫斯", "Zenith" to "제니스 ゼニス 真力时", "Breitling" to "브라이틀링 ブライトリング 百年灵", "Cartier" to "까르띠에 카르티에 カルティエ 卡地亚",
    "Sinn" to "진 ジン 辛恩", "Baltic" to "발틱 バルチック", "Vostok" to "보스톡 ボストーク 沃斯托克", "Sea-Gull" to "시걸 씨걸 シーガル 海鸥", "Ball" to "볼 ボール 波尔", "Bulova" to "부로바 ブローバ 宝路华",
    "Certina" to "써티나 서티나 サーチナ 雪铁纳", "Christopher Ward" to "크리스토퍼워드 크리스토퍼 워드 クリストファーウォード", "Doxa" to "독사 ドクサ 时度", "Frederique Constant" to "프레드릭콘스탄트 프레드릭 콘스탄트 フレデリックコンスタント 康斯登",
    "Invicta" to "인빅타 インビクタ 英威塔", "IWC" to "아이더블유씨 万国", "Junghans" to "융한스 ユンハンス 荣汉斯", "Laco" to "라코 ラコ 朗坤", "Mido" to "미도 ミドー 美度", "Montblanc" to "몽블랑 モンブラン 万宝龙", "Oris" to "오리스 オリス 豪利时",
    "Panerai" to "파네라이 パネライ 沛纳海", "Rado" to "라도 ラドー 雷达", "Raymond Weil" to "레이몬드웨일 레이몬드 웨일 レイモンドウェイル 蕾蒙威", "Squale" to "스콸레 스쿠알레 スクワーレ", "Steinhart" to "스타인하트 슈타인하트 シュタインハルト",
    "Stowa" to "스토바 ストーヴァ 诗多娃", "TAG Heuer" to "태그호이어 태그 호이어 タグホイヤー 泰格豪雅")

/** by a word in the model's name */
internal val SERIES = mapOf(
    "Black Bay" to "블랙베이 ブラックベイ 碧湾", "Pelagos" to "펠라고스 ペラゴス 领潜", "Ranger" to "레인저 レンジャー", "Submariner" to "서브마리너 サブマリーナ サブマリーナー 潜航者", "Datejust" to "데이저스트 데이트저스트 デイトジャスト 日志型", "GMT-Master" to "gmt마스터 gmtマスター 格林尼治型",
    "Explorer" to "익스플로러 エクスプローラー エクスプローラ 探险家型", "Oyster Perpetual" to "오이스터퍼페츄얼 오이스터퍼페추얼 オイスターパーペチュアル 蚝式恒动", "Sea-Dweller" to "씨드웰러 シードゥエラー 海使型", "Yacht-Master" to "요트마스터 ヨットマスター 游艇名仕", "Daytona" to "데이토나 デイトナ 迪通拿 地通拿",
    "Speedmaster" to "스피드마스터 スピードマスター 超霸", "Seamaster" to "씨마스터 시마스터 シーマスター 海马", "Aqua Terra" to "아쿠아테라 アクアテラ", "Constellation" to "컨스텔레이션 コンステレーション 星座", "Planet Ocean" to "플래닛오션 プラネットオーシャン 海洋宇宙", "De Ville" to "드빌 デビル デヴィル 碟飞",
    "Khaki" to "카키 カーキ 卡其", "Field" to "필드 フィールド", "Pioneer" to "파이오니어 パイオニア", "Aviation" to "에비에이션 アビエーション", "Navy" to "네이비 ネイビー", "Jazzmaster" to "재즈마스터 ジャズマスター 爵士", "Open Heart" to "오픈하트 オープンハート", "Viewmatic" to "뷰매틱 ビューマチック",
    "Frogman" to "프로그맨 フロッグマン", "Intra-Matic" to "인트라매틱 イントラマティック", "5 Sports" to "5스포츠 파이브스포츠 5スポーツ ファイブスポーツ", "Presage" to "프레사지 프레자지 プレザージュ", "Prospex" to "프로스펙스 プロスペックス", "Turtle" to "터틀 거북이 タートル", "Samurai" to "사무라이 サムライ",
    "Alpinist" to "알피니스트 アルピニスト", "Cocktail" to "칵테일 カクテル", "Hi-Beat" to "하이비트 ハイビート", "Bambino" to "밤비노 バンビーノ", "Kamasu" to "카마스 마코 カマス マコ", "Tsuyosa" to "츠요사 쯔요사 ツヨサ", "Promaster" to "프로마스터 プロマスター",
    "Powermatic" to "파워매틱 パワーマティック", "Gentleman" to "젠틀맨 ジェントルマン", "Le Locle" to "르로끌 ルロックル 力洛克", "Seastar" to "씨스타 시스타 シースター 海星", "Visodate" to "비소데이트 ヴィソデイト", "Spirit" to "스피릿 スピリット",
    "Conquest" to "콘퀘스트 하이드로콘퀘스트 コンクエスト ハイドロコンクエスト 康卡斯", "Master Collection" to "마스터컬렉션 マスターコレクション 名匠", "Legend" to "레전드 レジェンド", "Diver" to "다이버 ダイバー ダイバーズ 潜水", "Tangente" to "탄겐테 タンジェント", "Club Campus" to "클럽캠퍼스 クラブキャンパス",
    "Orion" to "오리온 オリオン", "Ludwig" to "루드비히 ルドヴィッヒ", "Chronomaster" to "크로노마스터 クロノマスター", "Navitimer" to "내비타이머 네비타이머 ナビタイマー 航空计时", "Superocean" to "슈퍼오션 スーパーオーシャン 超级海洋", "Chronomat" to "크로노맷 クロノマット", "Santos" to "산토스 サントス 山度士",
    "Flieger" to "플리거 フリーガー 飞行员", "Pilot" to "파일럿 パイロット 飞行员", "Amphibia" to "암피비아 アンフィビア", "Komandirskie" to "코만디르스키 コマンダスキー", "Trident" to "트라이던트 トライデント", "Engineer" to "엔지니어 エンジニア", "Max Bill" to "막스빌 マックスビル",
    "Ocean Star" to "오션스타 オーシャンスター 领航者", "Multifort" to "멀티포트 マルチフォート 舵手", "Baroncelli" to "바론첼리 バロンチェッリ 贝伦赛丽", "Big Crown" to "빅크라운 ビッグクラウン 大表冠", "Luminor" to "루미노르 ルミノール 庐米诺", "Marina" to "마리나 マリーナ",
    "Radiomir" to "라디오미르 ラジオミール 镭得米尔", "Submersible" to "섭머저블 서브머저블 サブマーシブル 潜行", "Captain Cook" to "캡틴쿡 キャプテンクック 库克船长", "Freelancer" to "프리랜서 フリーランサー 自由骑士", "Ocean One" to "오션원 オーシャンワン", "Aquascaphe" to "아쿠아스카프 アクアスカーフ",
    "Carrera" to "까레라 카레라 カレラ 卡莱拉", "Aquaracer" to "아쿠아레이서 アクアレーサー 竞潜", "Formula 1" to "포뮬러1 フォーミュラ1 f1")
