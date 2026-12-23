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
    "Stowa" to "스토바 ストーヴァ 诗多娃", "TAG Heuer" to "태그호이어 태그 호이어 タグホイヤー 泰格豪雅",
    "Audemars Piguet" to "오데마피게 오데마 피게 ap オーデマピゲ 爱彼", "Patek Philippe" to "파텍필립 파텍 필립 パテックフィリップ パテック 百达翡丽", "Vacheron Constantin" to "바쉐론콘스탄틴 바쉐론 콘스탄틴 ヴァシュロンコンスタンタン ヴァシュロン 江诗丹顿", "A. Lange & Söhne" to "랑에운트죄네 랑에 운트 죄네 sohne soehne ランゲ ランゲゾーネ 朗格",
    "Jaeger-LeCoultre" to "예거르쿨트르 예거 르쿨트르 jaeger lecoultre jlc ジャガールクルト ルクルト 积家", "Blancpain" to "블랑팡 ブランパン 宝珀", "Breguet" to "브레게 ブレゲ 宝玑", "Glashütte Original" to "글라슈테오리지널 글라슈테 오리지널 글라슈테오리지날 glashutte グラスヒュッテオリジナル グラスヒュッテ 格拉苏蒂",
    "Girard-Perregaux" to "제라드페리고 제라드 페리고 지라드페리고 girard perregaux gp ジラールペルゴ 芝柏", "Chopard" to "쇼파드 ショパール 萧邦", "Hublot" to "위블로 ウブロ 宇舶", "Bulgari" to "불가리 bvlgari ブルガリ 宝格丽", "Hermès" to "에르메스 hermes エルメス 爱马仕", "Chanel" to "샤넬 シャネル 香奈儿",
    "Piaget" to "피아제 ピアジェ 伯爵", "Ulysse Nardin" to "율리스나르덴 율리스 나르덴 율리스나르딘 ユリスナルダン 雅典", "H. Moser & Cie." to "모저 모저앤씨 モーザー 亨利慕时", "F.P. Journe" to "주른 에프피주른 fpj fp ジュルヌ", "Baume & Mercier" to "보메메르시에 보메 메르시에 보메앤메르시에 ボームメルシエ ボーム 名士",
    "Maurice Lacroix" to "모리스라크로와 모리스 라크로와 モーリスラクロア 艾美", "Bell & Ross" to "벨앤로스 벨로스 벨 로스 ベルロス 柏莱士", "Alpina" to "알피나 アルピナ", "Fortis" to "포티스 フォルティス", "Glycine" to "글라이신 글리신 グリシン 冠星", "Mühle Glashütte" to "뮐레 뮬레 글라슈테 muhle glashutte ミューレ 格拉苏蒂",
    "Damasko" to "다마스코 ダマスコ", "Archimede" to "아르키메데 アルキメデ", "Formex" to "포멕스 フォルメックス", "Victorinox" to "빅토리녹스 ビクトリノックス 维氏", "Swatch" to "스와치 スウォッチ 斯沃琪", "Eterna" to "에테르나 エテルナ 绮年华", "Davosa" to "다보사 ダボサ", "Mondaine" to "몬데인 モンディーン", "Yema" to "예마 イエマ",
    "Zodiac" to "조디악 ゾディアック", "Marathon" to "마라톤 マラソン", "Casio" to "카시오 カシオ 卡西欧", "Timex" to "타이맥스 타이멕스 タイメックス 天美时", "Raketa" to "라케타 ラケタ", "Poljot" to "폴조트 폴요트 ポレオット", "Vertex" to "버텍스 ヴァーテックス", "Studio Underd0g" to "스튜디오언더독 스튜디오 언더독 underdog スタジオアンダードッグ",
    "San Martin" to "산마틴 산 마틴 サンマーチン 圣马丁", "Pagani Design" to "파가니디자인 파가니 디자인 パガーニデザイン 帕加尼", "Steeldive" to "스틸다이브 スティールダイブ", "Addiesdive" to "아디스다이브 애디스다이브 アディスダイブ", "Unimatic" to "유니매틱 ユニマティック", "Dan Henry" to "댄헨리 댄 헨리 ダンヘンリー", "Islander" to "아일랜더 アイランダー",
    "Spinnaker" to "스피나커 スピニカー", "RZE" to "알지이", "Lorier" to "로리에 ロリエ", "Traska" to "트라스카 トラスカ", "Kurono Tokyo" to "쿠로노도쿄 쿠로노 도쿄 クロノトウキョウ", "Halios" to "할리오스 ハリオス", "Monta" to "몬타 モンタ", "Farer" to "패러 ファーラー",
    "Edox" to "에독스 エドックス 依度", "Tutima" to "투티마 チュチマ 帝玛", "Union Glashütte" to "유니온글라슈테 유니온 우니온 글라슈테 union glashutte ユニオングラスヒュッテ 宇联", "Bremont" to "브레몽 브레몬트 ブレモン 宝名", "Nivada Grenchen" to "니바다 그렌첸 ニバダ", "Serica" to "세리카 セリカ",
    "Louis Erard" to "루이에라르 루이 에라르 ルイエラール", "Epos" to "에포스 エポス 爱宝时", "Movado" to "모바도 モバード 摩凡陀", "Franck Muller" to "프랭크뮬러 프랑크뮬러 프랭크 프랑크 뮬러 フランクミュラー 法穆兰", "Louis Vuitton" to "루이비통 루이 비통 lv ルイヴィトン ルイビトン 路易威登", "Parmigiani Fleurier" to "파르미지아니 파르미자니 パルミジャーニ 帕玛强尼",
    "Carl F. Bucherer" to "칼부케러 칼 에프 부케러 부헤러 カールfブヘラ ブヘラ 宝齐莱", "Norqain" to "노르케인 노케인 ノルケイン", "Titoni" to "티토니 チトーニ 梅花", "MeisterSinger" to "마이스터징거 마이스터싱어 マイスタージンガー 明格", "Hanhart" to "한하르트 ハンハルト", "Circula" to "서큘라 치르쿨라 キルクラ",
    "Sternglas" to "스턴글라스 슈테른글라스 シュテルングラス", "Zeppelin" to "제플린 체펠린 체플린 ツェッペリン 齐柏林", "Furlan Marri" to "퍼랑마리 푸를랑마리 퍼랑 마리 ファーランマリ", "Atelier Wen" to "아틀리에웬 아틀리에 웬 アトリエウェン", "CIGA Design" to "시가디자인 씨가디자인 시가 디자인 シガデザイン 玺佳", "HMT" to "에이치엠티",
    "Zelos" to "젤로스 ゼロス", "anOrdain" to "아노데인 앤오데인 アンオーデイン", "Kuoe" to "쿠오에 쿠오이 クオイ", "Cronos" to "크로노스 クロノス", "Heimdallr" to "헤임달 ヘイムダル", "Baltany" to "발타니 バルタニー",
    "Shinola" to "시놀라 샤이놀라 シャイノーラ", "Corum" to "코룸 コルム 昆仑", "Venezianico" to "베네치아니코 ヴェネツィアニコ")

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
    "Carrera" to "까레라 카레라 カレラ 卡莱拉", "Aquaracer" to "아쿠아레이서 アクアレーサー 竞潜", "Formula 1" to "포뮬러1 フォーミュラ1 f1",
    "Murph" to "머피 머프 マーフ", "Expedition" to "익스페디션 エクスペディション", "Scuba" to "스쿠바 スキューバ", "Performer" to "퍼포머 パフォーマー", "Ventura" to "벤츄라 벤투라 ベンチュラ", "Ceramic" to "세라믹 セラミック 陶瓷", "Bronze" to "브론즈 ブロンズ 青铜", "Royal" to "로얄 로열 ロイヤル", "Prince" to "프린스 プリンス 王子", "Chrono" to "크로노 크로노그래프 クロノ クロノグラフ 计时",
    "Day-Date" to "데이데이트 デイデイト 星期日历型", "Sky-Dweller" to "스카이드웰러 スカイドゥエラー 纵航者", "Air-King" to "에어킹 エアキング 空中霸王", "Milgauss" to "밀가우스 ミルガウス", "Deepsea" to "딥씨 딥시 ディープシー", "Lady" to "레이디 レディ 女装", "Perpetual" to "퍼페츄얼 퍼페추얼 パーペチュアル",
    "Dark Side" to "다크사이드 ダークサイド 月之暗面", "Racing" to "레이싱 レーシング", "Reduced" to "리듀스드 リデュースド", "Railmaster" to "레일마스터 レイルマスター 铁霸", "Globemaster" to "글로브마스터 グローブマスター 尊霸", "Sumo" to "스모 スモウ", "Monster" to "몬스터 モンスター", "Tuna" to "튜나 참치 ツナ", "Speedtimer" to "스피드타이머 スピードタイマー",
    "King Seiko" to "킹세이코 킹 キングセイコー", "White Birch" to "자작나무 화이트버치 白樺 白桦", "Series 8" to "시리즈8 シリーズ8", "The Citizen" to "더시티즌 ザシチズン", "Zulu Time" to "줄루타임 ズールータイム", "Ultra-Chron" to "울트라크론 ウルトラクロン", "Ahoi" to "아호이 アホイ", "Metro" to "메트로 メトロ", "Tetra" to "테트라 テトラ", "Autobahn" to "아우토반 アウトバーン",
    "Defy" to "데피 デファイ", "Elite" to "엘리트 エリート", "Avenger" to "어벤저 アベンジャー 复仇者", "Colt" to "콜트 コルト", "Premier" to "프리미에르 プレミエ 璞雅", "Top Time" to "탑타임 トップタイム", "Ballon Bleu" to "발롱블루 バロンブルー 蓝气球", "Pasha" to "파샤 パシャ", "Drive" to "드라이브 ドライブ",
    "Commander" to "커맨더 コマンダー 指挥官", "Portugieser" to "포르투기저 포르투기즈 ポルトギーゼ 葡萄牙", "Portofino" to "포르토피노 ポートフィノ 柏涛菲诺", "Ingenieur" to "인제니어 인제뉴어 インヂュニア 工程师", "Big Pilot" to "빅파일럿 ビッグパイロット 大飞", "Spitfire" to "스핏파이어 スピットファイア", "Aquis" to "아퀴스 アクイス", "ProPilot" to "프로파일럿 プロパイロット",
    "Golden Horse" to "골든호스 ゴールデンホース 金马", "Monaco" to "모나코 モナコ 摩纳哥", "Autavia" to "오타비아 オータヴィア", "Link" to "링크 リンク", "Marine" to "마린 マリーン 航海", "Royal Oak" to "로얄오크 로열오크 ロイヤルオーク 皇家橡树", "Offshore" to "오프쇼어 オフショア 离岸型", "Jumbo" to "점보 ジャンボ", "Nautilus" to "노틸러스 ノーチラス 鹦鹉螺", "Aquanaut" to "아쿠아넛 アクアノート", "Calatrava" to "칼라트라바 カラトラバ",
    "Overseas" to "오버시즈 オーヴァーシーズ 纵横四海", "Fiftysix" to "피프티식스 フィフティーシックス 伍陆之型", "Patrimony" to "패트리모니 パトリモニー 传承", "Traditionnelle" to "트래디셔널 トラディショナル 传袭", "Lange 1" to "랑에1 ランゲ1", "Saxonia" to "삭소니아 サクソニア", "Odysseus" to "오디세우스 オデュッセウス", "Reverso" to "리베르소 レベルソ 翻转", "Master Control" to "마스터컨트롤 マスターコントロール", "Ultra Thin" to "울트라씬 ウルトラスリム", "Polaris" to "폴라리스 ポラリス 北宸",
    "Fifty Fathoms" to "피프티패덤즈 피프티패덤스 フィフティファゾムス 五十噚", "Bathyscaphe" to "바티스카프 バチスカーフ", "Classique" to "클래식 クラシック", "SeaQ" to "씨큐 シーキュー", "Senator" to "세네터 セネタ 议员", "Laureato" to "로레아토 ロレアート 桂冠", "Alpine Eagle" to "알파인이글 アルパインイーグル", "Big Bang" to "빅뱅 ビッグバン", "Classic Fusion" to "클래식퓨전 クラシックフュージョン 经典融合", "Octo" to "옥토 オクト", "Finissimo" to "피니씨모 피니시모 フィニッシモ",
    "Cape Cod" to "케이프코드 ケープコッド", "Polo" to "폴로 ポロ", "Clifton" to "클리프톤 クリフトン", "Riviera" to "리비에라 リビエラ", "Classima" to "클래시마 クラシマ", "Aikon" to "아이콘 アイコン", "Pontos" to "폰토스 ポントス", "Startimer" to "스타타이머 スタータイマー", "Seastrong" to "씨스트롱 シーストロング", "Airman" to "에어맨 エアマン", "Sistem51" to "시스템51 システム51", "KonTiki" to "콘티키 コンティキ", "Superman" to "슈퍼맨 スーパーマン", "Sea Wolf" to "씨울프 シーウルフ", "Edifice" to "에디피스 エディフィス", "Marlin" to "말린 マーリン",
    "Land-Dweller" to "랜드드웰러 ランドドゥエラー", "Broad Arrow" to "브로드애로우 ブロードアロー", "Moonphase" to "문페이즈 ムーンフェイズ 月相", "Chronoscope" to "크로노스코프 クロノスコープ", "vintage" to "빈티지 ヴィンテージ ビンテージ 复古", "Precision" to "프레시전 プレシジョン",
    "Marinemaster" to "마린마스터 マリーンマスター", "Willard" to "윌라드 ウィラード", "Tentagraph" to "텐타그래프 テンタグラフ", "Flyback" to "플라이백 フライバック 飞返", "DolceVita" to "돌체비타 ドルチェヴィータ 黛绰维纳", "Evolution" to "에볼루션 エボリューション",
    "Aquatimer" to "아쿠아타이머 アクアタイマー 海洋时计", "Datograph" to "다토그래프 ダトグラフ", "Cubitus" to "큐비투스 キュビタス", "Type XX" to "타입20 타입 タイプ", "Villeret" to "빌레레 ヴィルレ", "Geosphere" to "지오스피어 ジオスフェール",
    "Pano" to "파노 パノ 偏心", "Seventies" to "세븐티즈 セブンティーズ", "Tambour" to "땅부르 탕부르 タンブール", "Tonda" to "톤다 トンダ", "Vanguard" to "뱅가드 ヴァンガード", "Manero" to "마네로 マネロ 马利龙",
    "Seascoper" to "시스코퍼 シースコーパー 海洋探索", "Airmaster" to "에어마스터 エアマスター 空中霸王", "Noramis" to "노라미스 ノラミス", "Belisar" to "벨리사르 ベリサール", "Hydro-Sub" to "하이드로섭 ハイドロサブ", "Delfin" to "델핀 デルフィン",
    "Museum" to "뮤지엄 ミュージアム 博物馆", "Neverest" to "네버레스트 ネバレスト", "Disco Volante" to "디스코볼란테 ディスコヴォランテ", "Naos" to "나오스 ナオス", "Bodensee" to "보덴제 ボーデンゼー", "MECA-10" to "메카10 メカ10",
    "Square Bang" to "스퀘어뱅 スクエアバン", "Chronograph" to "크로노그래프 크로노 クロノグラフ 计时")
