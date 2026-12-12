/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.music.vivi.lyrics

/**
 * Diccionario de inglés: palabras ya partidas como se CANTAN (be-fore, beau-ti-ful, wa-ter).
 * Se consulta antes de las reglas de `LyricsSyllables.syllableCuts`, así que manda sobre ellas.
 *
 * - Cada entrada es la palabra con guiones entre sílabas. La palabra se saca quitando los guiones.
 * - Plurales y posesivos (-s, 's) se resuelven solos si la palabra base está aquí, salvo las que
 *   terminan en s, x, z, ch, sh, ce, ge, se, ze (esas ganan una sílaba: pal-a-ces): hay que escribirlas.
 * - Va por tandas (A–F, G–M, N–S, T–Z). Para añadir una tanda: una constante nueva y una línea en [TANDAS].
 */
internal object LyricsEnglishDict {

    /** Cortes de [w] (en minúscula, con apóstrofe recto) o null si no está en el diccionario. */
    fun cuts(w: String): List<Int>? {
        var spec = MAP[w]
        if (spec == null) {
            val base = when {
                w.endsWith("'s") -> w.dropLast(2)
                w.endsWith("s") -> w.dropLast(1)
                else -> null
            }
            if (base != null && base.length >= 4 && !SIBILANT_END.containsMatchIn(base)) {
                val baseSpec = MAP[base]
                if (baseSpec != null && baseSpec.contains('-')) spec = baseSpec + w.substring(base.length)
            }
        }
        if (spec == null) return null
        val out = ArrayList<Int>()
        var pos = 0
        for (ch in spec) {
            if (ch == '-') out.add(pos) else pos++
        }
        // Si no coincide el largo, no se usa (que mande la regla)
        return if (pos == w.length) out else null
    }

    private val SIBILANT_END = Regex("(s|x|z|ch|sh|ce|ge|se|ze)$")

    private val MAP: Map<String, String> by lazy {
        val m = HashMap<String, String>(2048)
        for (tanda in TANDAS) {
            for (spec in tanda.trim().split(Regex("\\s+"))) {
                if (spec.isNotEmpty()) m[spec.replace("-", "")] = spec
            }
        }
        m
    }

    /** Palabras donde las reglas se equivocan (se encontraron probando las reglas con cientos de palabras de letras). */
    private const val TANDA_EXTRA = """
nev-er e-lev-en el-e-ment el-e-ments cre-at-ing re-al-ized re-al-iz-ing lone-li-er lone-li-est busi-ness
ug-ly deep-ly cheap-ly steep-ly ma-chine ma-chines mi-chael ra-chel mi-chelle
no-thin' some-thin' an-y-thin' ev-ery-thin'
"""

    private val TANDAS = listOf(TANDA_A_F, TANDA_G_M, TANDA_N_S, TANDA_T_Z, TANDA_EXTRA)

    private const val TANDA_A_F = """
a-bove a-broad ab-sence ab-so-lute-ly ac-cept ac-ci-dent a-cross ac-tion ac-tor ad-dict ad-dic-tion
ad-dress ad-mit a-dore ad-ven-ture af-ford a-fraid af-ter af-ter-life af-ter-noon a-gain a-gainst ag-o-ny
a-gree a-head air-plane a-larm al-bum al-co-hol a-li-en a-li-ens a-live al-ley al-ley-way al-low al-most
a-lone al-read-y al-right al-so al-though al-ways a-mong an-cient an-gel an-ger an-gry an-i-mal an-them
a-no-ther anx-ious a-part ap-par-ent ap-pear ap-ple a-pril a-round ar-gue ar-gu-ment a-rise ar-my ar-rive
ar-row ar-tist ash-es a-shamed a-sleep at-tack at-tempt at-ten-tion at-ti-tude at-trac-tion au-di-ence
au-tumn av-e-nue a-void a-wake a-ware a-way a-while aw-ful
ba-by ba-bies back-seat back-yard bal-ance bal-co-ny bal-lad ban-dage ban-ner ba-na-na bar-gain bar-rel
bare-ly base-ment bat-tle bat-tle-field bea-con beau-ti-ful beau-ty be-cause be-come be-comes bed-room
bed-time beg-gar be-fore be-gan be-gin be-gins be-gun be-hind be-lieve be-lieved be-liev-er be-long be-low
be-neath be-side be-sides be-tray be-tween be-witch be-yond bi-cy-cle big-ger bil-lion birth-day
bit-ter bit-ter-sweet blan-ket blind-fold blood-shot blos-som bon-fire bor-der bor-row bot-tle bot-tom
bou-le-vard brace-let break-fast bright-er bril-liant bro-ken bro-ther bro-thers bub-ble bud-dy bul-let
bur-den bur-ied bus-y but-ter but-ter-fly but-ton
ca-ble cal-en-dar cam-er-a can-dle can-dy can-non can-not can-yon cap-ture car-ni-val car-pet car-ry
car-toon cas-tle ca-the-dral cau-tion cel-e-brate cel-e-bra-tion cel-lar cen-ter cen-tu-ry cer-e-mo-ny
cer-tain cer-tain-ly cham-ber cham-pagne cham-pi-on chan-de-lier chap-ter char-ac-ter cheer-ful chem-i-cal
cher-ry chick-en chil-dren child-hood chim-ney choc-o-late cho-sen christ-mas cig-a-rette cin-e-ma
cin-na-mon cir-cle cir-cus cit-i-zen ci-ty ci-ties clas-sic class-room clev-er cli-mate cloth-ing clo-ser
clos-et clum-sy co-caine cock-tail cof-fee cof-fin col-lapse col-lar col-lect col-lege col-lide col-or
col-or-ful col-ors com-bine com-e-dy com-fort com-fort-a-ble com-mit com-mon com-pa-ny com-pare com-pass
com-plain com-plete com-pli-ca-ted con-cert con-crete con-di-tion con-fess con-fes-sion con-fi-dence
con-fuse con-fused con-fu-sion con-nect con-nec-tion con-quer con-tact con-tin-ue con-trol con-vince
con-ver-sa-tion cop-y cop-per cor-ner cor-rect cos-tume cot-ton cot-tage coun-ter coun-try cou-ple
cour-age cou-sin cov-er cow-ard cow-boy co-zy crack-er cra-dle cra-zy crea-ture cred-it crick-et crim-i-nal
crim-son cri-sis crit-ic cross-road crowd-ed cru-el cru-el-ty crum-ble crys-tal cu-pid cu-ri-ous cur-rent
cur-tain cush-ion cus-tom cus-tom-er cu-tie cy-cle
dad-dy dai-ly dam-age dan-cer dan-ger dan-ger-ous dark-er dar-ling daugh-ter day-break day-dream day-light
dead-ly de-bate de-cade de-cay de-ceive de-cem-ber de-cide de-cid-ed de-ci-sion deep-er de-feat de-fend
de-gree de-lay de-light de-liv-er de-mand de-mon de-ni-al de-ny de-part de-pend de-serve des-ert de-sign
de-sire des-per-ate des-sert des-ti-ny de-tail de-tec-tive de-ter-mined de-vil de-vo-tion di-a-mond
di-a-monds di-a-ry dif-fer-ent dif-fi-cult din-ner di-rect di-rec-tion dirt-y dis-ap-pear dis-as-ter
dis-co dis-cov-er dis-ease dis-guise dis-tance dis-tant dis-turb di-vine doc-tor dol-lar dol-phin
dom-i-no don-key dou-ble drag-on dra-ma dream-er drea-my dress-es dress-er drif-ter drum-mer drunk-en
dy-na-mite
ea-ger ear-ly earth-quake ea-sy ea-si-er east-side ech-o e-clipse ed-u-ca-tion e-ffect ef-fort eigh-teen
ei-ther el-bow e-lec-tric el-e-phant el-e-va-tor em-brace em-per-or em-pire emp-ty en-chant-ed en-e-my
en-er-gy en-gine en-joy e-nor-mous e-nough en-ter en-ter-tain en-tire en-trance en-vy e-pic ep-i-sode
e-qual er-ror e-scape es-pe-cial-ly es-sence e-ter-nal e-ter-ni-ty e-ven e-ven-ing e-vent ev-i-dence e-vil
ex-act ex-act-ly ex-am-ple ex-cept ex-cite ex-cit-ed ex-cuse ex-er-cise ex-hale ex-ist ex-it ex-pect
ex-pense ex-pe-ri-ence ex-plain ex-plode ex-press ex-tra ex-treme eye-lash eye-lids
fab-ric fab-u-lous fad-ed fail-ure fair-y fair-ies fair-y-tale faith-ful fall-en fa-mil-iar fam-i-ly
fa-mous fan-cy fan-ta-sy fan-tas-tic far-ther fare-well farm-er fash-ion fast-er fa-ther fa-thers fa-tal
fa-vor fa-vor-ite fea-ture fea-ther fe-male fe-ver fif-teen fif-ty fight-er fig-ure fi-nal fi-nal-ly
fin-ger fin-gers fin-ish fire-place fire-work fire-works fish-er-man flash-back flash-light fla-vor
flick-er flow-er flow-ers flut-ter fol-low fol-lowed fol-low-er fool-ish foot-ball foot-print foot-step
foot-steps for-bid for-bid-den fore-head for-est for-ev-er for-get for-gave for-give for-got for-got-ten
for-mer for-tune for-ward foun-tain frag-ile fran-tic free-dom fren-zy fric-tion friend-ly friend-ship
fright-en fright-ened fro-zen fu-el fu-ner-al fun-ny fur-ther fu-ri-ous fu-ry fu-ture fuzz-y
"""

    private const val TANDA_G_M = """
gal-ler-y gam-ble gar-age gar-bage gar-den gar-dens gas-o-line gath-er gen-er-al gen-er-a-tion gen-er-ous
gen-tle gen-tly gen-u-ine ge-nius ghet-to gi-ant gift-ed gig-gle gin-ger gla-cier glad-ly glam-our glim-mer
glit-ter glo-bal glo-ri-ous glo-ry god-dess gol-den good-bye gos-sip got-ten gov-ern-ment grace-ful
gra-cious grand-fa-ther grand-ma grand-mo-ther grand-pa grate-ful grav-el grav-i-ty great-er greed-y
gre-nade gro-cer-y grum-ble guar-an-tee guard-i-an guid-ance guil-ty gui-tar gui-tars gun-shot gut-ter gyp-sy
hab-it hair-cut half-way hall-way hal-le-lu-jah hal-low-een ham-mer han-dle hand-some hap-pen hap-pened
hap-pi-er hap-pi-ly hap-pi-ness hap-py har-bor hard-er hard-ly har-mo-ny har-vest ha-tred haunt-ed hea-ven
hea-ven-ly head-line head-lights heart-ache heart-beat heart-break heart-break-er heart-bro-ken heav-y
hel-lo hel-met help-less her-o her-oes her-self hes-i-tate hid-den high-er high-light high-way hill-side
him-self his-to-ry hol-i-day hol-low ho-ly home-less home-sick home-town home-work hon-est hon-ey hon-or
hope-ful hope-less hor-ri-ble hor-ror hos-pi-tal hos-tage ho-tel hot-ter house-hold how-ev-er hu-man hum-ble
hun-dred hung-o-ver hun-gry hun-ter hur-ri-cane hur-ry hus-band hyp-o-crite
i-de-a i-de-al i-den-ti-ty id-i-ot i-dol ig-nore il-lu-sion im-age i-mag-ine i-mag-i-na-tion im-mor-tal
im-pact im-por-tant im-pos-si-ble im-press im-pressed im-pres-sive im-prove in-ci-dent in-clude in-come
in-cred-i-ble in-deed in-de-pen-dent in-door in-fant in-fi-nite in-fi-ni-ty in-flu-ence in-form in-hale
in-no-cence in-no-cent in-sane in-se-cure in-side in-sist in-som-ni-a in-spire in-spi-ra-tion in-stead
in-stinct in-stru-ment in-sult in-tense in-ten-tion in-ter-est in-ter-net in-ter-rupt in-ter-view in-tro
in-vade in-vent in-vis-i-ble in-vi-ta-tion in-vite in-volve i-ron is-land is-sue i-tem it-self i-vo-ry
ice-berg inch-es
jack-et jag-ged jan-u-ar-y jas-mine jeal-ous jeal-ou-sy jel-ly jel-ly-fish jer-sey jew-el jew-els jew-el-ry
jin-gle jol-ly jour-ney jour-neys ju-ly juke-box jug-gle jun-gle ju-ni-or junk-ie jus-tice jus-ti-fy ju-ve-nile
ka-ra-o-ke kar-ma keep-er ken-nel ker-nel ker-o-sene ket-tle key-board key-hole kid-nap kid-ney kil-ler
kil-o-me-ter kind-er kind-ly king-dom kiss-es kitch-en kit-ten knock-out knowl-edge knuck-le
la-bel la-bor lad-der la-dy la-dies land-lord land-scape lan-guage lan-tern lap-top la-ser late-ly lat-er
laugh-ter laun-dry lav-en-der law-yer la-zy lead-er lead-er-ship leath-er lec-ture leg-end leg-end-ar-y
lei-sure lem-on lem-on-ade les-son let-ter lev-el li-ar li-ars lib-er-ty life-line life-time light-er
light-house lim-it lin-ger li-on li-ons lip-stick liq-uid lis-ten lis-ten-er lit-tle live-ly lone-li-ness
lone-ly lone-some lov-er lov-ers love-ly low-er loy-al loy-al-ty luck-i-ly luck-y lug-gage lul-la-by lu-na-tic
lux-u-ry lyr-ics
ma-chine mag-a-zine mag-ic mag-i-cal ma-gi-cian mag-net maj-es-ty ma-jor ma-ma man-ner man-sion mar-a-thon
mar-ble mar-ket mar-riage mar-ried mar-ry mar-vel-ous mas-sive mas-ter mas-ter-piece ma-te-ri-al mat-ter
mat-tress ma-ture may-be may-or mead-ow mea-sure med-al med-i-cine me-di-um mel-low mel-o-dy mem-o-ry
mem-o-ries mem-ber men-tal men-tion mer-chant mer-ci-ful mer-cy mer-maid mer-ry mes-sage mes-sen-ger mes-sy
met-al mid-dle mid-night might-y mil-lion mil-lion-aire mil-lions min-gle min-is-ter mi-nor min-ute min-er-al
mir-a-cle mi-rage mir-ror mis-chief mis-er-a-ble mis-er-y mis-lead mis-take mis-ter mix-er mix-ture mo-bile
mock-ing-bird mod-el mod-ern mo-ment mo-ments mol-e-cule mom-my mon-day mon-ey mon-key mon-ster mon-sters
mon-u-ment mood-y moon-light moon-shine mor-al mor-ning mor-nings mos-qui-to moth-er moth-ers mo-tel mo-tion
mo-tor moun-tain moun-tains move-ment mov-ie mov-ies mud-dy mul-ti-ply mum-ble mur-der mur-der-er mus-cle
mu-se-um mu-sic mu-si-cal mu-si-cian my-self mys-ter-i-ous mys-ter-y mys-tic
"""

    private const val TANDA_N_S = """
na-ked nap-kin nar-ra-tor nar-row na-tion na-tion-al na-tive nat-u-ral nat-u-ral-ly na-ture naugh-ty nav-i-gate
nav-y near-ly nec-es-sar-y neck-lace nee-dle neg-a-tive neigh-bor neigh-bor-hood neigh-bors nei-ther
ner-vous net-work neu-tral nick-name nic-o-tine night-fall night-life night-mare night-time night-in-gale
nim-ble nine-teen nine-ty no-ble noi-sy non-sense nor-mal north-ern note-book no-tice nov-el no-vem-ber
nu-cle-ar num-ber nurs-er-y nut-meg ny-lon
oat-meal o-bey ob-ject ob-ses-sion ob-sta-cle ob-serve ob-vi-ous ob-vi-ous-ly oc-ca-sion oc-cu-py o-cean
o-ceans oc-to-ber of-fend of-fense of-fer of-fice of-fi-ces of-fi-cer of-fi-cial of-ten o-kay o-men o-me-ga
o-mit on-ion on-ly on-line o-pen o-pened o-pen-ly op-er-a op-er-ate op-er-a-tion op-po-nent op-pose op-po-site
o-pin-ion op-por-tu-ni-ty op-tion or-a-cle or-ange or-bit or-chard or-ches-tra or-der or-di-nar-y or-gan
o-rig-i-nal or-na-ment or-phan o-ther o-thers o-ther-wise out-cast out-come out-door out-doors out-fit
out-law out-let out-line out-look out-rage out-side out-sid-er out-ward o-val o-ven o-ver o-ver-all
o-ver-board o-ver-come o-ver-dose o-ver-flow o-ver-head o-ver-look o-ver-night o-ver-seas o-ver-take
o-ver-think o-ver-throw o-ver-time o-ver-whelm o-ver-whelmed own-er ox-y-gen oys-ter
pack-age pa-gan paint-er pal-ace pal-aces pan-cake pan-ic pan-ther pa-jam-as pa-per par-a-chute par-a-dise
par-a-dox par-a-graph par-al-lel par-a-noid par-don par-ent par-ents par-rot par-ti-cle par-tic-u-lar
part-ner par-ty pas-sage pas-sen-ger pas-sion pas-sion-ate pa-tience pa-tient pat-tern pave-ment pay-back
peace-ful pea-cock pea-nut ped-al pen-cil pen-du-lum pen-ny pent-house peo-ple pep-per per-fec-tion per-fect
per-fect-ly per-form per-for-mance per-fume per-haps per-i-od per-ma-nent per-mis-sion per-son per-son-al
per-son-al-i-ty per-suade phan-tom phar-ma-cy phi-los-o-phy phoe-nix pho-to pho-to-graph phys-i-cal pi-an-o
pick-up pic-ture pic-tures piec-es pi-geon pil-grim pil-lar pil-low pi-lot pi-o-neer pi-rate pis-tol pitch-er
pit-y piz-za plan-et plan-ets plas-tic plat-form plat-i-num play-er play-ground play-mate pleas-ant
pleas-ure plen-ty plum-ber pock-et po-em po-et po-et-ic po-et-ry poi-son po-lar po-lice pol-i-cy po-lite
pol-ish pon-der po-ny pop-corn pop-u-lar pop-u-la-tion por-ce-lain por-trait po-si-tion pos-i-tive pos-si-ble
pos-si-bly pos-ses-sion post-card po-ta-to pov-er-ty pow-der prac-tice prai-rie preach-er pre-cious pre-dict
pre-fer preg-nant prej-u-dice pre-pare pres-ence pres-ent pres-i-dent pre-serve pres-sure pre-tend pret-ty
pret-ti-er pre-vent price-less pri-mal prince prin-ces prin-cess prin-ci-ple pri-or pri-or-i-ty pris-on
pris-on-er pri-va-cy pri-vate priv-i-lege prob-a-bly prob-lem pro-ceed pro-cess pro-claim prod-i-gy prod-uct
pro-duce pro-fes-sion pro-fes-sion-al prof-it prog-ress pro-ject prom-ise prom-ised prop-er prop-er-ly
prop-er-ty proph-et pro-pos-al pro-pose pro-tect pro-tec-tion pro-tec-tor pro-test pro-vide pro-voke psy-cho
psy-chic pub-lic pub-lish pud-dle pul-pit pump-kin pun-ish pup-pet pup-py pur-chase pure-ly pur-ple pur-pose
pur-sue pur-suit puz-zle pyr-a-mid
qual-i-ty quan-ti-ty quar-rel quar-ter quea-sy ques-tion ques-tions quick-ly quick-sand qui-et qui-et-ly
quirk-y quiv-er
rab-bit rac-coon ra-dar ra-di-ant ra-di-o rail-road rain-bow rain-drop rain-drops rain-y ran-dom ran-ger
ran-som rap-id rap-ture rare-ly ras-cal rath-er rat-tle rat-tle-snake ra-ven ra-zor re-act re-ac-tion
read-er re-al-ize re-al-i-ty rea-son rea-sons re-bel re-bel-lion re-call re-ceive re-cent re-cent-ly rec-i-pe
reck-less rec-og-nize rec-ord re-cov-er re-deem re-duce re-flect re-flec-tion re-flex ref-uge ref-u-gee
re-gime re-gret reg-u-lar re-hab re-hearse rein-deer re-ject re-joice re-la-tion re-la-tion-ship re-lax
re-lease re-lief rel-a-tive re-li-gion re-main re-mem-ber re-mem-bers re-mind re-mind-er rem-e-dy re-mix
re-mote re-move ren-e-gade re-new re-pair re-peat re-pent re-place re-play re-ply re-port rep-re-sent
rep-u-ta-tion re-quest re-quire res-cue re-search res-i-dent re-sist re-solve re-sort re-source re-spect
re-spond re-sponse re-spon-si-ble rest-less res-tau-rant re-store re-sult re-tire re-treat re-turn re-un-ion
re-veal re-venge re-verse re-view re-vive re-volt re-volve re-volv-er rev-o-lu-tion re-ward re-wind rib-bon
rid-dle rid-er ri-dic-u-lous ri-fle ri-ot riv-er riv-ers ri-val road-side rob-ber rob-in ro-bot rock-et
rock-star rol-ler ro-mance ro-man-tic roof-top room-mate ro-sa-ry rot-ten ro-tate rou-tine roy-al roy-al-ty
rub-ber ru-in ru-ins ru-mor rum-ble run-a-way run-ner run-way rus-ty ruth-less
sac-ri-fice sa-cred sad-dle sad-ly safe-ty sai-lor sal-ad sal-va-tion sam-ple sap-phire sar-casm sat-el-lite
sat-is-fied sat-is-fy sat-ur-day sau-sage sav-age sav-ior scan-dal scar-let scar-y scat-ter scen-er-y
sched-ule schol-ar sci-ence sci-en-tist scis-sors scor-pi-on scrib-ble sculp-ture sea-gull sea-son sea-sons
sea-shore sec-ond sec-re-tar-y se-cret se-crets sec-tion se-cure se-cu-ri-ty se-lect self-ish sen-ior
sen-sa-tion sen-si-tive sen-tence sep-a-rate sep-tem-ber se-quence se-ri-ous ser-pent ser-vant ser-vice
ses-sion set-tle sev-en sev-en-teen sev-en-ty sev-er-al se-vere shad-ow shad-ows shal-low shat-ter shel-ter
shep-herd shim-mer shi-ny ship-wreck shiv-er short-er shot-gun shoul-der show-er shuf-fle side-kick side-walk
sig-nal sig-na-ture si-lence si-lent sil-ly sil-ver sim-ple sim-ply sin-cere sing-er sing-ers sin-gle
sin-is-ter si-ren sis-ter sis-ters sit-u-a-tion six-teen six-ty skel-e-ton skin-ny sky-line sky-scrap-er
slav-er-y sleep-er sleep-less sleep-y slen-der slip-per slip-per-y slum-ber small-er smug-gle snow-ball
snow-flake snow-man snow-storm so-ber so-ci-e-ty so-fa soft-ly so-lar sol-dier sol-id sol-i-tude so-lo
so-lu-tion some-bo-dy some-how some-one some-thing some-times some-what soon-er sor-cer-er sor-row sor-ry
sound-track south-ern sou-ve-nir spar-kle spar-row speak-er spe-cial spe-cial-ly spec-ta-cle spec-trum
speech-less speed-way spi-der spi-ral spir-it spir-its splen-did splen-dor spot-light spring-time squad-ron
squir-rel sta-ble sta-di-um stage-coach stair-case stair-way stal-lion stan-dard star-burst star-dust
star-light star-ry star-tle sta-tion stead-y ste-re-o stitch-es stom-ach stor-age storm-y sto-ry sto-ries
strand-ed stran-ger stran-gers straw-ber-ry street-light strength-en stress-ful strong-er stub-born stum-ble
stu-dent stu-di-o stu-pid sub-ject sub-urb sub-way suc-ceed suc-cess suc-cess-ful sud-den sud-den-ly suf-fer
suf-fer-ing sug-ar sug-gest sum-mer sum-mers sun-day sun-flow-er sun-light sun-rise sun-set sun-shine su-per
su-per-star sunk-en sup-per sup-ply sup-port sup-pose sure-ly sur-face sur-geon sur-prise sur-prised
sur-ren-der sur-round sur-vive sur-vi-vor sus-pect sus-pi-cious swal-low sweat-er sweet-er sweet-heart
sweet-ness sym-bol sym-pa-thy syr-up sys-tem
"""

    private const val TANDA_T_Z = """
tab-loid ta-ble tac-tic tai-lor tal-ent tal-ent-ed tam-bou-rine tan-ge-rine tan-gle tar-get tar-nish tast-y
tat-too tav-ern tea-cher tea-pot tear-drop tear-drops tech-nique tech-nol-o-gy tee-nage tee-na-ger
tel-e-phone tel-e-vi-sion tem-per tem-per-a-ture tem-ple temp-ta-tion ten-ant ten-der ten-der-ly ten-nis
ten-sion ter-ri-ble ter-ri-bly ter-rif-ic ter-ri-fied ter-ri-fy ter-ri-to-ry ter-ror text-book tex-ture
thank-ful the-a-ter the-o-ry ther-a-py ther-mal there-fore think-er thirst-y thir-teen thir-ty thor-ough
thought-ful thou-sand thou-sands threat-en thrill-er through-out thun-der thun-der-bolt thun-der-storm
tick-et tick-le ti-ger ti-gers tight-rope tim-ber ti-ny tip-toe tis-sue ti-tle to-bac-co to-day tod-dler
to-geth-er toi-let tol-er-ate to-ma-to tomb-stone to-mor-row to-night ton-ic tooth-brush top-ic top-ple
tor-ment tor-na-do tor-pe-do tor-toise tor-ture to-tal to-tal-ly tour-na-ment tour-ist to-ward tox-ic trac-tor
tra-di-tion traf-fic trag-ic trag-e-dy trail-er train-er trai-tor tram-ple tran-quil trans-fer trans-form
trans-late trans-mit trans-par-ent trans-port trav-el trav-el-er trav-els treach-er-ous trea-sure trea-sures
treat-ment tre-men-dous trem-ble trem-or tres-pass tri-al tri-an-gle tri-bal trib-ute trick-y tri-fle
trig-ger trip-le tri-umph tro-phy trop-i-cal trou-ble trou-bled trou-bles trum-pet truth-ful tues-day tu-lip
tum-ble tun-nel tur-key tur-tle tux-e-do twen-ty twi-light twin-kle twist-ed ty-phoon ty-pi-cal type-writ-er
ty-rant
ug-ly ul-ti-mate um-brel-la un-a-ble un-be-liev-a-ble un-break-a-ble un-cle un-clear un-con-di-tion-al
un-der un-der-ground un-der-stand un-der-stood un-der-world un-do un-done un-eas-y un-fair un-fin-ished un-fold
un-for-giv-en un-for-get-ta-ble un-hap-py un-ho-ly u-ni-corn u-ni-form u-nion u-nique u-nit u-ni-ted u-ni-verse
u-ni-ver-si-ty un-kind un-known un-less un-like un-lock un-luck-y un-re-al un-seen un-stop-pa-ble un-sure un-til
un-told u-nu-su-al un-want-ed un-wind up-beat up-date up-grade up-hill up-load up-on up-per up-right up-set
up-side up-stairs up-town up-ward ur-ban ur-gent u-su-al u-su-al-ly ut-ter ut-ter-ly u-to-pi-a u-ku-le-le
va-ca-tion val-en-tine val-ley val-ue val-ues vam-pire van-ish van-i-ty va-nil-la var-i-ous vel-vet ven-det-ta
ven-geance ven-om ven-om-ous ven-ture ver-dict ver-sion ver-y ves-sel vet-er-an vi-bra-tion vi-brate
vic-tim vic-tor vic-to-ry vid-e-o vid-e-os vig-il vig-or vil-lage vil-lain vi-nyl vi-o-lence vi-o-lent vi-o-let
vi-o-lin vi-per vir-gin vir-tue vis-age vis-i-ble vi-sion vi-sions vis-it vis-i-tor vi-tal viv-id vo-cal
vol-ca-no vol-ume voo-doo voy-age voy-ag-er vul-ner-a-ble
wag-on wait-er wait-ress wal-let wal-low wal-nut wan-der wan-dered wan-der-er wan-ders want-ed war-drobe
ware-house war-rior war-riors waste-land wa-ter wa-ters wa-ter-fall wa-ter-mel-on wa-ter-proof wa-ver wave-length
way-side way-ward weak-en weak-er weak-ness wealth-y weap-on weap-ons wear-y wea-ther web-site wed-ding
wed-nes-day week-day week-end week-ly weight-less wel-come wel-fare west-ern whip-lash whirl-pool whirl-wind
whis-kers whis-key whis-per whis-pers whis-tle whole-some wick-ed wide-ly wid-ow wil-der-ness wild-fire
wild-flow-er wild-life wil-low win-dow win-dows wind-mill wind-shield win-ner win-ter wire-less wis-dom wish-es
wit-ness witch-es with-er wiz-ard wob-ble wom-an wom-en won-der won-dered won-der-ful won-der-land won-ders
wood-en wood-land work-er work-ers work-out world-wide wor-ry wor-ried wor-ries wor-ship worth-less wor-thy
wound-ed wreck-age wres-tle wrin-kle writ-er writ-ers
xy-lo-phone
year-ly yel-low yes-ter-day yo-gurt yon-der young-er young-ster your-self youth-ful yum-my
zeal-ous ze-bra ze-nith zeph-yr zep-pe-lin zer-o zig-zag zil-lion zip-per zo-di-ac zom-bie zom-bies
"""
}
