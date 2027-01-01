/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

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
ne-ver e-le-ven e-le-ment e-le-ments cre-at-ing re-a-lized re-a-liz-ing lone-li-er lone-li-est busi-ness
ug-ly deep-ly cheap-ly steep-ly ma-chine ma-chines mi-chael ra-chel mi-chelle
no-thin' some-thin' any-thin' e-very-thin'
rea-dy
"""

    /**
     * Tanda de canciones (v17): palabras comunes de letras donde las reglas se equivocaban.
     * Superlativos y comparativos (-est, -er) con la terminación aparte, y "-ered" con la raíz entera.
     */
    private const val TANDA_CANCIONES = """
co-vered re-co-vered dis-co-vered un-co-vered un-co-ver shi-vered
near-est dear-est clear-est cheap-est sweet-est weird-est brav-est fast-est clos-est dark-est weak-est
hard-est soft-est deep-est kind-est old-est cold-est bold-est wild-est pur-est rar-est saf-est san-est
near-er clear-er dear-er cheap-er weird-er bra-ver
ne-ver-land e-ver-land
dar-lin' nash-ville brook-lyn se-at-tle flor-i-da shake-speare ein-stein e-li-za-beth
"""

    /**
     * Palabras que se cantan con la consonante en la sílaba siguiente (fo-re-ver, to-wer, lo-yal)
     * o con las dos vocales juntas (dia-mond). Los plurales salen solos.
     */
    private const val TANDA_CANTADA = """
fo-re-ver fo-re-ver-more dia-mond lo-yal lo-yal-ty lo-yal-ties lo-yal-ly ro-yal ro-yal-ty
ro-yal-ties ro-yal-ly vo-yage vo-ya-ges vo-ya-ger to-wer to-wered po-wer po-wered
po-wer-ful em-po-wer em-po-wered su-per-po-wer flo-wer flo-wered flo-wer-y sun-flo-wer wild-flo-wer
sho-wer sho-wered lo-wer lo-wered co-ward vo-wel to-wel
"""

    private val TANDAS = listOf(TANDA_A_F, TANDA_G_M, TANDA_N_S, TANDA_T_Z, TANDA_EXTRA, TANDA_CANCIONES, TANDA_CANTADA, TANDA_HABLADA, TANDA_PROBADA)

    /** Halladas probando en bloque: compuestas (sand-storm, look-out) y sueltas. */
    private const val TANDA_PROBADA = """
birth-stone brim-stone gem-stone moon-stone sand-stone mile-stone corner-stone head-stone mill-stone gold-stone blood-stone
sand-storm rain-storm wind-storm snow-storm fire-storm
door-step door-stop side-step foot-step over-step short-stop back-stop sun-spot spot-light stop-light
look-out walk-out rain-out burn-out break-out drop-out fall-out hand-out work-load ship-yard bone-yard back-yard grave-yard
bed-rock heart-wood hand-off hand-shake drop-let book-let book-end break-up break-age take-off take-over make-up make-o-ver wake-up
walk-o-ver left-o-ver hang-o-ver fly-o-ver stop-o-ver hand-o-ver
home-made home-ward home-land fire-arm fire-wa-ter side-arm fore-arm under-arm there-af-ter here-af-ter
over-use over-age over-state under-state under-age
down-stairs down-state off-line off-load off-end
play-thing sun-bed sea-bed water-bed river-bed road-bed hot-bed day-bed hot-head hot-house dog-house out-house bug-house
cat-walk foot-hill foot-way foot-work foot-race out-ride out-walk out-work
con-science con-scious val-u-a-ble val-u-a-bles eve-ning eve-nings new-ly-wed ham-ster
ho-nest spi-rit vine-yard ve-ry na-tio-nal te-le-scope cha-rac-ter ca-ta-stro-phe ge-o-gra-phy pa-ra-chute pa-ra-graph
re-write re-writes re-start re-wrote re-writ-ten un-spo-ken un-writ-ten un-stea-dy un-scathed dis-ho-nest un-spea-ka-ble un-stuck un-wrap un-wrapped
"""

    /** Como se dicen al hablar, no como en el diccionario (mi-se-ry, no mis-er-y). Va la última: manda. */
    private const val TANDA_HABLADA = """
qui-ver qui-vered qui-ve-ring mi-se-ry mi-se-ries mi-se-ra-ble mys-te-ry mys-te-ries mys-te-ri-ous
pa-ra-dise pa-ro-dy pa-ro-dies fu-ne-ral ga-la-xy ga-la-xies pro-mi-sing ga-lley
mi-ra-cle mi-ra-cles o-ra-cle o-ra-cles dir-ty dir-ty-ing thirs-ty tas-ty migh-ty
re-at-tach re-at-tached re-at-tach-es re-at-tach-ing re-at-tach-ment re-at-tempt re-at-tempts re-at-temp-ted
re-ad-just re-ad-jus-ted re-ad-just-ing re-ad-just-ment re-ad-mit re-a-dapt re-ac-quaint re-ac-quain-ted
re-ac-cept re-al-lo-cate
moo-dy moo-di-ness stea-dy stea-di-er gree-dy weal-thy hea-vy lu-cky lu-cki-er lu-cki-est lu-cki-ly un-lu-cky tri-cky tri-cki-er fuz-zy slee-py stor-my rai-ny sca-ry fai-ry wea-ry un-ea-sy quir-ky pi-cky yu-cky
it-chy it-chi-er cat-chy sket-chy sket-chi-er wit-chy stret-chy pat-chy scrat-chy eigh-ty weigh-ty
bu-ried wret-ched soft-ware land-slide hair-style life-style like-wise hand-wri-ting
chan-ging chan-ger chan-gers ran-ging ar-ran-ging
shoul-da coul-da woul-da migh-ta gran-de lou-is so-phi-a flo-ri-da dub-lin an-ge-les mon-tre-al le-ah no-ah jo-ey chlo-e ry-an
gal-le-ry gro-ce-ry sce-ne-ry nur-se-ry sec-re-ta-ry ne-ces-sa-ry or-di-na-ry ja-nu-a-ry le-gen-da-ry sla-ve-ry slip-pe-ry flo-we-ry si-tu-ate si-tu-a-ted
"""

    private const val TANDA_A_F = """
a-bove a-broad ab-sence ab-so-lute-ly ac-cept ac-ci-dent a-cross ac-tion ac-tor ad-dict ad-dic-tion
ad-dress ad-mit a-dore ad-ven-ture af-ford a-fraid af-ter af-ter-life af-ter-noon a-gain a-gainst a-go-ny
a-gree a-head air-plane a-larm al-bum al-co-hol a-li-en a-li-ens a-live al-ley al-ley-way al-low al-most
a-lone al-rea-dy al-right al-so al-though al-ways a-mong an-cient an-gel an-ger an-gry a-ni-mal an-them
a-no-ther anx-ious a-part ap-par-ent ap-pear ap-ple a-pril a-round ar-gue ar-gu-ment a-rise ar-my ar-rive
ar-row ar-tist ash-es a-shamed a-sleep at-tack at-tempt at-ten-tion at-ti-tude at-trac-tion au-di-ence
au-tumn a-ve-nue a-void a-wake a-ware a-way a-while aw-ful
ba-by ba-bies back-seat back-yard ba-lance bal-co-ny bal-lad ban-dage ban-ner ba-na-na bar-gain bar-rel
bare-ly base-ment bat-tle bat-tle-field bea-con beau-ti-ful beau-ty be-cause be-come be-comes bed-room
bed-time beg-gar be-fore be-gan be-gin be-gins be-gun be-hind be-lieve be-lieved be-liev-er be-long be-low
be-neath be-side be-sides be-tray be-tween be-witch be-yond bi-cy-cle big-ger bil-lion birth-day
bit-ter bit-ter-sweet blan-ket blind-fold blood-shot blos-som bon-fire bor-der bor-row bot-tle bot-tom
bou-le-vard brace-let break-fast bright-er bril-liant bro-ken bro-ther bro-thers bub-ble bud-dy bul-let
bur-den bur-ied bu-sy but-ter but-ter-fly but-ton
ca-ble ca-len-dar ca-me-ra can-dle can-dy can-non can-not ca-nyon cap-ture car-ni-val car-pet car-ry
car-toon cas-tle ca-the-dral cau-tion ce-le-brate ce-le-bra-tion cel-lar cen-ter cen-tu-ry cer-e-mo-ny
cer-tain cer-tain-ly cham-ber cham-pagne cham-pi-on chan-de-lier chap-ter char-ac-ter cheer-ful che-mi-cal
cher-ry chick-en chil-dren child-hood chim-ney cho-co-late cho-sen christ-mas ci-ga-rette ci-ne-ma
cin-na-mon cir-cle cir-cus ci-ti-zen ci-ty ci-ties clas-sic class-room cle-ver cli-mate cloth-ing clo-ser
clo-set clum-sy co-caine cock-tail cof-fee cof-fin col-lapse col-lar col-lect col-lege col-lide co-lor
co-lor-ful co-lors com-bine co-me-dy com-fort com-fort-a-ble com-mit com-mon com-pa-ny com-pare com-pass
com-plain com-plete com-pli-ca-ted con-cert con-crete con-di-tion con-fess con-fes-sion con-fi-dence
con-fuse con-fused con-fu-sion con-nect con-nec-tion con-quer con-tact con-ti-nue con-trol con-vince
con-ver-sa-tion co-py cop-per cor-ner cor-rect cos-tume cot-ton cot-tage coun-ter coun-try cou-ple
cour-age cou-sin co-ver cow-boy co-zy crack-er cra-dle cra-zy crea-ture cre-dit crick-et cri-mi-nal
crim-son cri-sis cri-tic cross-road crow-ded cru-el cru-el-ty crum-ble crys-tal cu-pid cu-ri-ous cur-rent
cur-tain cush-ion cus-tom cus-to-mer cu-tie cy-cle
dad-dy dai-ly da-mage dan-cer dan-ger dan-ger-ous dark-er dar-ling daugh-ter day-break day-dream day-light
dead-ly de-bate de-cade de-cay de-ceive de-cem-ber de-cide de-ci-ded de-ci-sion deep-er de-feat de-fend
de-gree de-lay de-light de-li-ver de-mand de-mon de-ni-al de-ny de-part de-pend de-serve de-sert de-sign
de-sire des-per-ate des-sert des-ti-ny de-tail de-tec-tive de-ter-mined de-vil de-vo-tion
di-a-ry dif-fer-ent dif-fi-cult din-ner di-rect di-rec-tion dirt-y dis-ap-pear dis-as-ter
dis-co dis-co-ver dis-ease dis-guise dis-tance dis-tant dis-turb di-vine doc-tor dol-lar dol-phin
do-mi-no don-key dou-ble dra-gon dra-ma dream-er drea-my dress-es dress-er drif-ter drum-mer drunk-en
dy-na-mite
ea-ger ear-ly earth-quake ea-sy ea-si-er east-side ech-o e-clipse e-du-ca-tion e-ffect ef-fort eigh-teen
ei-ther el-bow e-lec-tric e-le-phant e-le-va-tor em-brace em-per-or em-pire emp-ty en-chan-ted e-ne-my
e-ner-gy en-gine en-joy e-nor-mous e-nough en-ter en-ter-tain en-tire en-trance en-vy e-pic e-pi-sode
e-qual er-ror e-scape es-pe-cial-ly es-sence e-ter-nal e-ter-ni-ty e-ven e-ven-ing e-vent e-vi-dence e-vil
ex-act ex-act-ly ex-am-ple ex-cept ex-cite ex-ci-ted ex-cuse ex-er-cise ex-hale ex-ist ex-it ex-pect
ex-pense ex-pe-ri-ence ex-plain ex-plode ex-press ex-tra ex-treme eye-lash eye-lids
fab-ric fa-bu-lous fa-ded fail-ure fair-y fair-ies fair-y-tale faith-ful fall-en fa-mi-liar fa-mi-ly
fa-mous fan-cy fan-ta-sy fan-tas-tic far-ther fare-well farm-er fash-ion fast-er fa-ther fa-thers fa-tal
fa-vor fa-vor-ite fea-ture fea-ther fe-male fe-ver fif-teen fif-ty fight-er fi-gure fi-nal fi-nal-ly
fin-ger fin-gers fi-nish fire-place fire-work fire-works fish-er-man flash-back flash-light fla-vor
flick-er flut-ter fol-low fol-lowed fol-low-er fool-ish foot-ball foot-print foot-step
foot-steps for-bid for-bid-den fore-head for-est for-get for-gave for-give for-got for-got-ten
for-mer for-tune for-ward foun-tain fra-gile fran-tic free-dom fren-zy fric-tion friend-ly friend-ship
fright-en fright-ened fro-zen fu-el fu-ner-al fun-ny fur-ther fu-ri-ous fu-ry fu-ture fuzz-y
"""

    private const val TANDA_G_M = """
gal-ler-y gam-ble gar-age gar-bage gar-den gar-dens ga-so-line ga-ther ge-ne-ral ge-ne-ra-tion ge-ne-rous
gen-tle gen-tly ge-nu-ine ge-nius ghet-to gi-ant gif-ted gig-gle gin-ger gla-cier glad-ly gla-mour glim-mer
glit-ter glo-bal glo-ri-ous glo-ry god-dess gol-den good-bye gos-sip got-ten go-vern-ment grace-ful
gra-cious grand-fa-ther grand-ma grand-mo-ther grand-pa grate-ful gra-vel gra-vi-ty great-er greed-y
gre-nade gro-cer-y grum-ble guar-an-tee guard-i-an gui-dance guil-ty gui-tar gui-tars gun-shot gut-ter gyp-sy
ha-bit hair-cut half-way hall-way hal-le-lu-jah hal-low-een ham-mer han-dle hand-some hap-pen hap-pened
hap-pi-er hap-pi-ly hap-pi-ness hap-py har-bor hard-er hard-ly har-mo-ny har-vest ha-tred haun-ted hea-ven
hea-ven-ly head-line head-lights heart-ache heart-beat heart-break heart-break-er heart-bro-ken heav-y
hel-lo hel-met help-less he-ro he-roes her-self he-si-tate hid-den high-er high-light high-way hill-side
him-self his-to-ry ho-li-day hol-low ho-ly home-less home-sick home-town home-work hon-est ho-ney ho-nor
hope-ful hope-less hor-ri-ble hor-ror hos-pi-tal hos-tage ho-tel hot-ter house-hold how-e-ver hu-man hum-ble
hun-dred hung-o-ver hun-gry hun-ter hur-ri-cane hur-ry hus-band hy-po-crite
i-de-a i-de-al i-den-ti-ty i-di-ot i-dol ig-nore il-lu-sion i-mage i-ma-gine i-ma-gi-na-tion im-mor-tal
im-pact im-por-tant im-pos-si-ble im-press im-pressed im-pres-sive im-prove in-ci-dent in-clude in-come
in-cre-di-ble in-deed in-de-pen-dent in-door in-fant in-fi-nite in-fi-ni-ty in-flu-ence in-form in-hale
in-no-cence in-no-cent in-sane in-se-cure in-side in-sist in-som-ni-a in-spire in-spi-ra-tion in-stead
in-stinct in-stru-ment in-sult in-tense in-ten-tion in-ter-est in-ter-net in-ter-rupt in-ter-view in-tro
in-vade in-vent in-vi-si-ble in-vi-ta-tion in-vite in-volve i-ron is-land is-sue i-tem it-self i-vo-ry
ice-berg inch-es
jack-et jag-ged ja-nu-ar-y jas-mine jea-lous jea-lou-sy jel-ly jel-ly-fish jer-sey jew-el jew-els jew-el-ry
jin-gle jol-ly jour-ney jour-neys ju-ly juke-box jug-gle jun-gle ju-ni-or junk-ie jus-tice jus-ti-fy ju-ve-nile
ka-ra-o-ke kar-ma keep-er ken-nel ker-nel ker-o-sene ket-tle key-board key-hole kid-nap kid-ney kil-ler
ki-lo-me-ter kind-er kind-ly king-dom kiss-es kitch-en kit-ten knock-out knowl-edge knuck-le
la-bel la-bor lad-der la-dy la-dies land-lord land-scape lan-guage lan-tern lap-top la-ser late-ly la-ter
laugh-ter laun-dry la-ven-der law-yer la-zy lead-er lead-er-ship lea-ther lec-ture le-gend le-gend-ar-y
lei-sure le-mon le-mo-nade les-son let-ter le-vel li-ar li-ars li-ber-ty life-line life-time light-er
light-house li-mit lin-ger li-on li-ons lip-stick li-quid lis-ten lis-te-ner lit-tle live-ly lone-li-ness
lone-ly lone-some lo-ver lo-vers love-ly luck-i-ly luck-y lug-gage lul-la-by lu-na-tic
lux-u-ry lyr-ics
ma-chine ma-ga-zine ma-gic ma-gi-cal ma-gi-cian mag-net ma-jes-ty ma-jor ma-ma man-ner man-sion mar-a-thon
mar-ble mar-ket mar-riage mar-ried mar-ry mar-ve-lous mas-sive mas-ter mas-ter-piece ma-te-ri-al mat-ter
mat-tress ma-ture may-be may-or mea-dow mea-sure me-dal me-di-cine me-di-um mel-low me-lo-dy me-mo-ry
me-mo-ries mem-ber men-tal men-tion mer-chant mer-ci-ful mer-cy mer-maid mer-ry mes-sage mes-sen-ger mes-sy
me-tal mid-dle mid-night might-y mil-lion mil-lion-aire mil-lions min-gle mi-nis-ter mi-nor mi-nute mi-ne-ral
mir-a-cle mi-rage mir-ror mis-chief mis-er-a-ble mis-er-y mis-lead mis-take mis-ter mix-er mix-ture mo-bile
mock-ing-bird mo-del mo-dern mo-ment mo-ments mo-le-cule mom-my mon-day mo-ney mon-key mon-ster mon-sters
mo-nu-ment mood-y moon-light moon-shine mor-al mor-ning mor-nings mos-qui-to mo-ther mo-thers mo-tel mo-tion
mo-tor moun-tain moun-tains move-ment mo-vie mo-vies mud-dy mul-ti-ply mum-ble mur-der mur-der-er mus-cle
mu-se-um mu-sic mu-si-cal mu-si-cian my-self mys-ter-i-ous mys-ter-y mys-tic
"""

    private const val TANDA_N_S = """
na-ked nap-kin nar-ra-tor nar-row na-tion na-tion-al na-tive na-tu-ral na-tu-ral-ly na-ture naugh-ty na-vi-gate
na-vy near-ly ne-ces-sar-y neck-lace nee-dle ne-ga-tive neigh-bor neigh-bor-hood neigh-bors nei-ther
ner-vous net-work neu-tral nick-name ni-co-tine night-fall night-life night-mare night-time night-in-gale
nim-ble nine-teen nine-ty no-ble noi-sy non-sense nor-mal north-ern note-book no-tice no-vel no-vem-ber
nu-cle-ar num-ber nurs-er-y nut-meg ny-lon
oat-meal o-bey ob-ject ob-ses-sion ob-sta-cle ob-serve ob-vi-ous ob-vi-ous-ly oc-ca-sion oc-cu-py o-cean
o-ceans oc-to-ber of-fend of-fense of-fer of-fice of-fi-ces of-fi-cer of-fi-cial of-ten o-kay o-men o-me-ga
o-mit o-nion on-ly on-line o-pen o-pened o-pen-ly o-pe-ra o-pe-rate o-pe-ra-tion op-po-nent op-pose op-po-site
o-pi-nion op-por-tu-ni-ty op-tion or-a-cle or-ange or-bit or-chard or-ches-tra or-der or-di-nar-y or-gan
o-ri-gi-nal or-na-ment or-phan o-ther o-thers o-ther-wise out-cast out-come out-door out-doors out-fit
out-law out-let out-line out-look out-rage out-side out-si-der out-ward o-val o-ven o-ver o-ver-all
o-ver-board o-ver-come o-ver-dose o-ver-flow o-ver-head o-ver-look o-ver-night o-ver-seas o-ver-take
o-ver-think o-ver-throw o-ver-time o-ver-whelm o-ver-whelmed own-er ox-y-gen oys-ter
pack-age pa-gan paint-er pa-lace pa-laces pan-cake pa-nic pan-ther pa-ja-mas pa-per par-a-chute par-a-dise
par-a-dox par-a-graph par-al-lel par-a-noid par-don par-ent par-ents par-rot par-ti-cle par-ti-cu-lar
part-ner par-ty pas-sage pas-sen-ger pas-sion pas-sion-ate pa-tience pa-tient pat-tern pave-ment pay-back
peace-ful pea-cock pea-nut pe-dal pen-cil pen-du-lum pen-ny pent-house peo-ple pep-per per-fec-tion per-fect
per-fect-ly per-form per-for-mance per-fume per-haps per-i-od per-ma-nent per-mis-sion per-son per-so-nal
per-so-na-li-ty per-suade phan-tom phar-ma-cy phi-lo-so-phy phoe-nix pho-to pho-to-graph phy-si-cal pi-a-no
pick-up pic-ture pic-tures piec-es pi-geon pil-grim pil-lar pil-low pi-lot pi-o-neer pi-rate pis-tol pitch-er
pi-ty piz-za pla-net pla-nets plas-tic plat-form pla-ti-num play-er play-ground play-mate plea-sant
plea-sure plen-ty plum-ber pock-et po-em po-et po-e-tic po-et-ry poi-son po-lar po-lice po-li-cy po-lite
po-lish pon-der po-ny pop-corn po-pu-lar po-pu-la-tion por-ce-lain por-trait po-si-tion po-si-tive pos-si-ble
pos-si-bly pos-ses-sion post-card po-ta-to po-ver-ty pow-der prac-tice prai-rie preach-er pre-cious pre-dict
pre-fer preg-nant pre-ju-dice pre-pare pre-sence pre-sent pre-si-dent pre-serve pres-sure pre-tend pret-ty
pret-ti-er pre-vent price-less pri-mal prince prin-ces prin-cess prin-ci-ple pri-or pri-or-i-ty pri-son
pri-so-ner pri-va-cy pri-vate pri-vi-lege pro-ba-bly prob-lem pro-ceed pro-cess pro-claim pro-di-gy pro-duct
pro-duce pro-fes-sion pro-fes-sion-al pro-fit prog-ress pro-ject pro-mise pro-mised pro-per pro-per-ly
pro-per-ty proph-et pro-po-sal pro-pose pro-tect pro-tec-tion pro-tec-tor pro-test pro-vide pro-voke psy-cho
psy-chic pub-lic pub-lish pud-dle pul-pit pump-kin pu-nish pup-pet pup-py pur-chase pure-ly pur-ple pur-pose
pur-sue pur-suit puz-zle pyr-a-mid
qua-li-ty quan-ti-ty quar-rel quar-ter quea-sy ques-tion ques-tions quick-ly quick-sand qui-et qui-et-ly
quirk-y quiv-er
rab-bit rac-coon ra-dar ra-di-ant ra-di-o rail-road rain-bow rain-drop rain-drops rain-y ran-dom ran-ger
ran-som ra-pid rap-ture rare-ly ras-cal ra-ther rat-tle rat-tle-snake ra-ven ra-zor re-act re-ac-tion
read-er re-a-lize re-a-li-ty rea-son rea-sons re-bel re-bel-lion re-call re-ceive re-cent re-cent-ly re-ci-pe
reck-less re-cog-nize re-cord re-co-ver re-deem re-duce re-flect re-flec-tion re-flex re-fuge re-fu-gee
re-gime re-gret re-gu-lar re-hab re-hearse rein-deer re-ject re-joice re-la-tion re-la-tion-ship re-lax
re-lease re-lief re-la-tive re-li-gion re-main re-mem-ber re-mem-bers re-mind re-mind-er re-me-dy re-mix
re-mote re-move re-ne-gade re-new re-pair re-peat re-pent re-place re-play re-ply re-port rep-re-sent
re-pu-ta-tion re-quest re-quire res-cue re-search re-si-dent re-sist re-solve re-sort re-source re-spect
re-spond re-sponse re-spon-si-ble rest-less res-tau-rant re-store re-sult re-tire re-treat re-turn re-u-nion
re-veal re-venge re-verse re-view re-vive re-volt re-volve re-volv-er re-vo-lu-tion re-ward re-wind rib-bon
rid-dle ri-der ri-di-cu-lous ri-fle ri-ot ri-ver ri-vers ri-val road-side rob-ber ro-bin ro-bot rock-et
rock-star rol-ler ro-mance ro-man-tic roof-top room-mate ro-sa-ry rot-ten ro-tate rou-tine
rub-ber ru-in ru-ins ru-mor rum-ble run-a-way run-ner run-way rus-ty ruth-less
sac-ri-fice sa-cred sad-dle sad-ly safe-ty sai-lor sa-lad sal-va-tion sam-ple sap-phire sar-casm sa-tel-lite
sa-tis-fied sa-tis-fy sa-tur-day sau-sage sa-vage sa-vior scan-dal scar-let scar-y scat-ter sce-ner-y
sche-dule scho-lar sci-ence sci-en-tist scis-sors scor-pi-on scrib-ble sculp-ture sea-gull sea-son sea-sons
sea-shore se-cond sec-re-tar-y se-cret se-crets sec-tion se-cure se-cu-ri-ty se-lect self-ish se-nior
sen-sa-tion sen-si-tive sen-tence se-pa-rate sep-tem-ber se-quence se-ri-ous ser-pent ser-vant ser-vice
ses-sion set-tle se-ven se-ven-teen se-ven-ty se-ve-ral se-vere sha-dow sha-dows shal-low shat-ter shel-ter
shep-herd shim-mer shi-ny ship-wreck shi-ver short-er shot-gun shoul-der shuf-fle side-kick side-walk
sig-nal sig-na-ture si-lence si-lent sil-ly sil-ver sim-ple sim-ply sin-cere sing-er sing-ers sin-gle
si-nis-ter si-ren sis-ter sis-ters si-tu-a-tion six-teen six-ty ske-le-ton skin-ny sky-line sky-scra-per
sla-ver-y sleep-er sleep-less sleep-y slen-der slip-per slip-per-y slum-ber small-er smug-gle snow-ball
snow-flake snow-man snow-storm so-ber so-ci-e-ty so-fa soft-ly so-lar sol-dier so-lid so-li-tude so-lo
so-lu-tion some-bo-dy some-how some-one some-thing some-times some-what soon-er sor-cer-er sor-row sor-ry
sound-track south-ern sou-ve-nir spar-kle spar-row speak-er spe-cial spe-cial-ly spec-ta-cle spec-trum
speech-less speed-way spi-der spi-ral spir-it spir-its splen-did splen-dor spot-light spring-time squad-ron
squir-rel sta-ble sta-di-um stage-coach stair-case stair-way stal-lion stan-dard star-burst star-dust
star-light star-ry star-tle sta-tion stead-y ste-re-o stitch-es sto-mach stor-age storm-y sto-ry sto-ries
stran-ded stran-ger stran-gers straw-ber-ry street-light strength-en stress-ful strong-er stub-born stum-ble
stu-dent stu-di-o stu-pid sub-ject su-burb sub-way suc-ceed suc-cess suc-cess-ful sud-den sud-den-ly suf-fer
suf-fer-ing su-gar sug-gest sum-mer sum-mers sun-day sun-light sun-rise sun-set sun-shine su-per
su-per-star sunk-en sup-per sup-ply sup-port sup-pose sure-ly sur-face sur-geon sur-prise sur-prised
sur-ren-der sur-round sur-vive sur-vi-vor sus-pect sus-pi-cious swal-low sweat-er sweet-er sweet-heart
sweet-ness sym-bol sym-pa-thy syr-up sys-tem
"""

    private const val TANDA_T_Z = """
tab-loid ta-ble tac-tic tai-lor ta-lent ta-len-ted tam-bou-rine tan-ge-rine tan-gle tar-get tar-nish tast-y
tat-too ta-vern teach-er tea-pot tear-drop tear-drops tech-nique tech-no-lo-gy tee-nage tee-na-ger
te-le-phone te-le-vi-sion tem-per tem-per-a-ture tem-ple temp-ta-tion te-nant ten-der ten-der-ly ten-nis
ten-sion ter-ri-ble ter-ri-bly ter-ri-fic ter-ri-fied ter-ri-fy ter-ri-to-ry ter-ror text-book tex-ture
thank-ful the-a-ter the-o-ry ther-a-py ther-mal there-fore think-er thirst-y thir-teen thir-ty thor-ough
thought-ful thou-sand thou-sands threat-en thrill-er through-out thun-der thun-der-bolt thun-der-storm
tick-et tick-le ti-ger ti-gers tight-rope tim-ber ti-ny tip-toe tis-sue ti-tle to-bac-co to-day tod-dler
to-ge-ther toi-let to-le-rate to-ma-to tomb-stone to-mor-row to-night to-nic tooth-brush to-pic top-ple
tor-ment tor-na-do tor-pe-do tor-toise tor-ture to-tal to-tal-ly tour-na-ment tour-ist to-ward tox-ic trac-tor
tra-di-tion traf-fic tra-gic tra-ge-dy trail-er train-er trai-tor tram-ple tran-quil trans-fer trans-form
trans-late trans-mit trans-par-ent trans-port tra-vel tra-ve-ler tra-vels treach-er-ous trea-sure trea-sures
treat-ment tre-men-dous trem-ble tre-mor tres-pass tri-al tri-an-gle tri-bal tri-bute trick-y tri-fle
trig-ger trip-le tri-umph tro-phy tro-pi-cal trou-ble trou-bled trou-bles trum-pet truth-ful tues-day tu-lip
tum-ble tun-nel tur-key tur-tle tux-e-do twen-ty twi-light twin-kle twis-ted ty-phoon ty-pi-cal type-wri-ter
ty-rant
ug-ly ul-ti-mate um-brel-la un-a-ble un-be-liev-a-ble un-break-a-ble un-cle un-clear un-con-di-tion-al
un-der un-der-ground un-der-stand un-der-stood un-der-world un-do un-done un-eas-y un-fair un-fi-nished un-fold
un-for-gi-ven un-for-get-ta-ble un-hap-py un-ho-ly u-ni-corn u-ni-form u-nion u-nique u-nit u-ni-ted u-ni-verse
u-ni-ver-si-ty un-kind un-known un-less un-like un-lock un-luck-y un-re-al un-seen un-stop-pa-ble un-sure un-til
un-told u-nu-su-al un-wan-ted un-wind up-beat up-date up-grade up-hill up-load u-pon up-per up-right up-set
up-side up-stairs up-town up-ward ur-ban ur-gent u-su-al u-su-al-ly ut-ter ut-ter-ly u-to-pi-a u-ku-le-le
va-ca-tion va-len-tine val-ley va-lue va-lues vam-pire va-nish va-ni-ty va-nil-la var-i-ous vel-vet ven-det-ta
ven-geance ve-nom ve-no-mous ven-ture ver-dict ver-sion ver-y ves-sel ve-te-ran vi-bra-tion vi-brate
vic-tim vic-tor vic-to-ry vi-de-o vi-de-os vi-gil vi-gor vil-lage vil-lain vi-nyl vi-o-lence vi-o-lent vi-o-let
vi-o-lin vi-per vir-gin vir-tue vi-sage vi-si-ble vi-sion vi-sions vi-sit vi-si-tor vi-tal vi-vid vo-cal
vol-ca-no vo-lume voo-doo vul-ner-a-ble
wa-gon wait-er wait-ress wal-let wal-low wal-nut wan-der wan-dered wan-der-er wan-ders wan-ted war-drobe
ware-house war-rior war-riors waste-land wa-ter wa-ters wa-ter-fall wa-ter-me-lon wa-ter-proof wa-ver wave-length
way-side way-ward weak-en weak-er weak-ness wealth-y wea-pon wea-pons wear-y wea-ther web-site wed-ding
wed-nes-day week-day week-end week-ly weight-less wel-come wel-fare west-ern whip-lash whirl-pool whirl-wind
whis-kers whis-key whis-per whis-pers whis-tle whole-some wi-cked wide-ly wi-dow wil-der-ness wild-fire
wild-life wil-low win-dow win-dows wind-mill wind-shield win-ner win-ter wire-less wis-dom wish-es
wit-ness witch-es wi-ther wi-zard wob-ble wo-man wo-men won-der won-dered won-der-ful won-der-land won-ders
wood-en wood-land work-er work-ers work-out world-wide wor-ry wor-ried wor-ries wor-ship worth-less wor-thy
woun-ded wreck-age wres-tle wrin-kle wri-ter wri-ters
xy-lo-phone
year-ly yel-low yes-ter-day yo-gurt yon-der young-er young-ster your-self youth-ful yum-my
zea-lous ze-bra ze-nith zeph-yr zep-pe-lin ze-ro zig-zag zil-lion zip-per zo-di-ac zom-bie zom-bies
"""
}
