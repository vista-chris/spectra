#include "spectra/spl_analyzer.hpp"

#include <algorithm>
#include <array>
#include <cmath>
#include <complex>

namespace spectra {
namespace {

constexpr double kPi = 3.14159265358979323846;
constexpr double kF1Hz = 20.598997;
constexpr double kF2Hz = 107.65265;
constexpr double kF3Hz = 737.86223;
constexpr double kF4Hz = 12194.217;
constexpr double kFastRefHz = 1000.0;

/**
 * Log-coefficients of fitted analog weighting prototypes. See docs/spl.md for the design method.
 * A: numerator spare quadratic (2 params), two denominator quadratics (4), two linear poles (2).
 * C: numerator spare quadratic (2), two denominator quadratics (4).
 * The fit cancels the bilinear frequency warp so the digital magnitude tracks IEC 61672-1 across
 * the standardized band at these common input rates. Other rates use the plain bilinear prototype.
 */
struct PrototypeFit {
    std::uint32_t sampleRate;
    std::array<double, 8> a;
    std::array<double, 6> c;
};

constexpr std::array<PrototypeFit, 13> kFittedPrototypes{{
    {8000u,
     {11.7257964871, 21.5491056488, 5.55610381223, 9.72614548747, 11.6957437965,
      21.4607414184, 6.51647815755, 8.413123831},
     {11.5832336749, 21.3309647567, 5.55605339157, 9.72628561245, 11.5450019868,
      21.231818113}},
    {11025u,
     {12.0213095546, 22.1629623508, 5.55603597279, 9.72614399986, 11.9600760439,
      21.9877184685, 6.51688957813, 8.42603461976},
     {11.9513968697, 22.0556607148, 5.55589252497, 9.72638870693, 11.8845614061,
      21.8747355435}},
    {16000u,
     {12.3792610761, 22.9062999495, 5.55583589045, 9.72609662551, 12.2595150475,
      22.5596298813, 6.51740189813, 8.43357663136},
     {12.3529070462, 22.8653295327, 5.5558774082, 9.72641192375, 12.2296845696,
      22.5158535729}},
    {22050u,
     {12.7185720956, 23.6080506152, 5.55559118553, 9.72603031588, 12.5273848568,
      23.0245129202, 6.51788990283, 8.43673198633},
     {12.7040032163, 23.585218727, 5.5559640521, 9.72637824518, 12.5101259754,
      23.0000779285}},
    {32000u,
     {13.2118041852, 24.5975738493, 5.5557414803, 9.72608035214, 12.9384839337,
      23.6118478004, 6.51765646896, 8.43916672368},
     {13.207064519, 24.590458997, 5.55619661092, 9.72627113695, 12.9324414464,
      23.6039202308}},
    {44100u,
     {15.5753847238, 27.6711357407, 5.55852091825, 9.72691535116, 14.3543874355,
      25.1580644451, 6.51286189108, 8.44397400737},
     {17.7306123866, 29.8591096964, 5.55672385691, 9.72600908354, 14.4236445904,
      25.2321766622}},
    {48000u,
     {12.4254038775, 22.8748370364, 5.55599688285, 9.72615456626, 11.4035001431,
      21.4410523152, 6.51725067367, 8.44021831861},
     {12.4314937146, 22.912390866, 5.55606742076, 9.72633227608, 11.4205341275,
      21.4782564885}},
    {64000u,
     {12.8168074534, 24.080895413, 5.55623574361, 9.72622898518, 11.8030674858,
      22.229476107, 6.51683107881, 8.44114393232},
     {12.8167852068, 24.0819444908, 5.55625470457, 9.72624382396, 11.8039222115,
      22.2307542868}},
    {88200u,
     {13.12872105, 24.7526396092, 5.55626382518, 9.72623775057, 11.8768297182,
      22.3684066083, 6.51678660275, 8.44139947085},
     {13.1285329964, 24.7525450024, 5.5562654871, 9.72623901194, 11.8769043173,
      22.3685139785}},
    {96000u,
     {13.2109322387, 24.9222767598, 5.55626503777, 9.72623816446, 11.8870330378,
      22.3883695211, 6.51678529426, 8.44143739091},
     {13.2107631412, 24.9221553949, 5.55626595075, 9.72623885702, 11.8870747522,
      22.3884293536}},
    {176400u,
     {13.8093237736, 26.1343870745, 5.55626656087, 9.72623880566, 11.9241578581,
      22.4620345691, 6.51678572788, 8.44157658861},
     {13.809267775, 26.1343228909, 5.55626657761, 9.72623881841, 11.9241587062,
      22.4620357752}},
    {192000u,
     {13.8933993818, 26.3033603741, 5.55626657929, 9.7262388231, 11.9265734213,
      22.466860278, 6.5167858989, 8.44158558124},
     {13.8933624351, 26.3033181674, 5.5562665887, 9.72623883042, 11.9265738507,
      22.4668608836}},
    {384000u,
     {14.5701731459, 27.6698693164, 5.55626664184, 9.72623889019, 11.9364369312,
      22.4865766784, 6.51678661502, 8.44162207601},
     {14.5717862506, 27.6719409748, 5.55626662712, 9.72623888234, 11.9364361239,
      22.4865755128}},
}};

struct Prototype {
    std::array<double, 8> a{};
    std::array<double, 6> c{};
    bool fitted = false;
};

Prototype prototypeFor(std::uint32_t sampleRate) noexcept {
    for (const PrototypeFit& fit : kFittedPrototypes) {
        if (fit.sampleRate == sampleRate) {
            return Prototype{fit.a, fit.c, true};
        }
    }

    // Plain bilinear prototype: original analog poles and two spare zeros at -2*fs. This is the
    // same starting prototype the fitted rates use, without the warp-cancelling fit.
    const double fs = static_cast<double>(sampleRate);
    const double w1 = 2.0 * kPi * kF1Hz;
    const double w2 = 2.0 * kPi * kF2Hz;
    const double w3 = 2.0 * kPi * kF3Hz;
    const double w4 = 2.0 * kPi * kF4Hz;
    Prototype plain{};
    plain.a = {std::log(4.0 * fs), std::log(4.0 * fs * fs), std::log(2.0 * w1),
               std::log(w1 * w1), std::log(2.0 * w4), std::log(w4 * w4), std::log(w2),
               std::log(w3)};
    plain.c = {std::log(4.0 * fs), std::log(4.0 * fs * fs), std::log(2.0 * w1),
               std::log(w1 * w1), std::log(2.0 * w4), std::log(w4 * w4)};
    plain.fitted = false;
    return plain;
}

struct SectionCoefficients {
    double b0 = 1.0;
    double b1 = 0.0;
    double b2 = 0.0;
    double a1 = 0.0;
    double a2 = 0.0;
};

/** Bilinear image of (s^2 + n1*s + n0) / (s^2 + d1*s + d0) with s = k (1 - z^-1)/(1 + z^-1). */
SectionCoefficients quadraticSection(double n1, double n0, double d1, double d0,
                                     double k) noexcept {
    const double numerator0 = k * k + n1 * k + n0;
    const double numerator1 = -2.0 * k * k + 2.0 * n0;
    const double numerator2 = k * k - n1 * k + n0;
    const double denominator0 = k * k + d1 * k + d0;
    const double denominator1 = -2.0 * k * k + 2.0 * d0;
    const double denominator2 = k * k - d1 * k + d0;
    return {numerator0 / denominator0, numerator1 / denominator0, numerator2 / denominator0,
            denominator1 / denominator0, denominator2 / denominator0};
}

/** Bilinear image of s^2 / ((s + w2)(s + w3)). */
SectionCoefficients zeroSquaredOverLinears(double w2, double w3, double k) noexcept {
    const double denominator0 = (k + w2) * (k + w3);
    const double denominator1 = (w2 - k) * (k + w3) + (k + w2) * (w3 - k);
    const double denominator2 = (w2 - k) * (w3 - k);
    return {k * k / denominator0, -2.0 * k * k / denominator0, k * k / denominator0,
            denominator1 / denominator0, denominator2 / denominator0};
}

}  // namespace

SplAnalyzer::SplAnalyzer() noexcept = default;

void SplAnalyzer::resetFilters() noexcept {
    for (WeightingFilter& filter : filters_) {
        for (Biquad& section : filter.sections) {
            section.s1 = 0.0;
            section.s2 = 0.0;
        }
    }
}

void SplAnalyzer::resetMeasurementState() noexcept {
    resetFilters();
    fastPower_.fill(0.0);
    slowPower_.fill(0.0);
    energy_.fill(0.0);
    peakPower_.fill(0.0);
    fastMaxPower_.fill(0.0);
    slowMaxPower_.fill(0.0);
    fastMinPower_.fill(0.0);
    slowMinPower_.fill(0.0);
    measurementInitialized_ = false;
    sampleCount_ = 0;
}

void SplAnalyzer::publishEmpty() noexcept {
    publishFrame_ = SplFrame{};
    publishFrame_.floorDb = kSplFloorDb;
    frameBuffer_.publish(publishFrame_);
}

void SplAnalyzer::resetForStream() noexcept {
    configuredRate_ = 0;
    weightingFit_ = false;
    fastAlpha_ = 1.0;
    slowAlpha_ = 1.0;
    filters_ = {};
    resetMeasurementState();
    sequence_ = 0;
    resetRequested_.store(false, std::memory_order_release);
    publishEmpty();
}

void SplAnalyzer::requestReset() noexcept {
    resetRequested_.store(true, std::memory_order_release);
}

float SplAnalyzer::powerToDb(double power) noexcept {
    if (!(power > 0.0) || !std::isfinite(power)) return kSplFloorDb;
    const double db = 10.0 * std::log10(power);
    if (!(db > static_cast<double>(kSplFloorDb))) return kSplFloorDb;
    if (!std::isfinite(db)) return kSplFloorDb;
    return static_cast<float>(db);
}

void SplAnalyzer::buildWeightingFilters(std::uint32_t sampleRate) noexcept {
    filters_ = {};
    const Prototype a = prototypeFor(sampleRate);
    const Prototype c = prototypeFor(sampleRate);
    weightingFit_ = a.fitted && c.fitted;
    const double k = 2.0 * static_cast<double>(sampleRate);

    // A weighting: s^4 (s^2 + n1 s + n0) / [((s^2+d1s+d0)_1) ((s^2+d1s+d0)_2) (s+w2)(s+w3)].
    WeightingFilter& filterA = filters_[kSplWeightingA];
    filterA.count = 3;
    const std::array<SectionCoefficients, 3> aSections{{
        quadraticSection(std::exp(a.a[0]), std::exp(a.a[1]), std::exp(a.a[2]),
                         std::exp(a.a[3]), k),
        quadraticSection(0.0, 0.0, std::exp(a.a[4]), std::exp(a.a[5]), k),
        zeroSquaredOverLinears(std::exp(a.a[6]), std::exp(a.a[7]), k),
    }};
    for (std::size_t index = 0; index < aSections.size(); ++index) {
        Biquad& bq = filterA.sections[index];
        bq.b0 = aSections[index].b0;
        bq.b1 = aSections[index].b1;
        bq.b2 = aSections[index].b2;
        bq.a1 = aSections[index].a1;
        bq.a2 = aSections[index].a2;
        bq.s1 = 0.0;
        bq.s2 = 0.0;
    }

    // C weighting: s^2 (s^2 + n1 s + n0) / [((s^2+d1s+d0)_1) ((s^2+d1s+d0)_2)].
    WeightingFilter& filterC = filters_[kSplWeightingC];
    filterC.count = 2;
    const std::array<SectionCoefficients, 2> cSections{{
        quadraticSection(std::exp(c.c[0]), std::exp(c.c[1]), std::exp(c.c[2]),
                         std::exp(c.c[3]), k),
        quadraticSection(0.0, 0.0, std::exp(c.c[4]), std::exp(c.c[5]), k),
    }};
    for (std::size_t index = 0; index < cSections.size(); ++index) {
        Biquad& bq = filterC.sections[index];
        bq.b0 = cSections[index].b0;
        bq.b1 = cSections[index].b1;
        bq.b2 = cSections[index].b2;
        bq.a1 = cSections[index].a1;
        bq.a2 = cSections[index].a2;
        bq.s1 = 0.0;
        bq.s2 = 0.0;
    }

    // Pin each digital cascade to exactly 0 dB at 1 kHz. Scale one section of the cascade so the
    // whole product is normalized (scaling every section would scale by gain^-sections).
    const double omega = 2.0 * kPi * kFastRefHz / static_cast<double>(sampleRate);
    const std::complex<double> x(std::cos(omega), -std::sin(omega));
    for (std::uint32_t weighting : {kSplWeightingA, kSplWeightingC}) {
        WeightingFilter& filter = filters_[weighting];
        std::complex<double> product(1.0, 0.0);
        for (std::uint32_t index = 0; index < filter.count; ++index) {
            const Biquad& bq = filter.sections[index];
            const std::complex<double> numerator = bq.b0 + bq.b1 * x + bq.b2 * x * x;
            const std::complex<double> denominator = 1.0 + bq.a1 * x + bq.a2 * x * x;
            product *= numerator / denominator;
        }
        const double gain = std::abs(product);
        if (gain > 0.0 && std::isfinite(gain)) {
            const double inverse = 1.0 / gain;
            filter.sections[0].b0 *= inverse;
            filter.sections[0].b1 *= inverse;
            filter.sections[0].b2 *= inverse;
        }
    }
}

void SplAnalyzer::configureForRate(std::uint32_t sampleRate) noexcept {
    buildWeightingFilters(sampleRate);
    const double rate = static_cast<double>(sampleRate);
    fastAlpha_ = 1.0 - std::exp(-1.0 / (rate * kSplFastTimeSeconds));
    slowAlpha_ = 1.0 - std::exp(-1.0 / (rate * kSplSlowTimeSeconds));
    configuredRate_ = sampleRate;
    resetMeasurementState();
}

void SplAnalyzer::process(const float* interleavedSamples,
                          std::uint32_t frames,
                          std::uint32_t channels,
                          std::uint32_t sampleRate) noexcept {
    if (interleavedSamples == nullptr || frames == 0 || channels == 0 || sampleRate == 0) {
        return;
    }
    if (configuredRate_ != sampleRate) {
        configureForRate(sampleRate);
    }
    if (resetRequested_.exchange(false, std::memory_order_acq_rel)) {
        resetMeasurementState();
    }

    const bool firstBlock = !measurementInitialized_;
    std::array<double, kSplWeightingCount> blockPower{};

    for (std::uint32_t frame = 0; frame < frames; ++frame) {
        const float input = interleavedSamples[static_cast<std::size_t>(frame) * channels];
        const double x = std::isfinite(input) ? static_cast<double>(input) : 0.0;

        std::array<double, kSplWeightingCount> values{};
        values[0] = x;  // Z weighting is a true bypass in the time domain.
        for (std::uint32_t weighting = kSplWeightingA; weighting <= kSplWeightingC; ++weighting) {
            WeightingFilter& filter = filters_[weighting];
            double y = x;
            for (std::uint32_t section = 0; section < filter.count; ++section) {
                y = filter.sections[section].process(y);
            }
            values[weighting] = y;
        }

        for (std::uint32_t weighting = 0; weighting < kSplWeightingCount; ++weighting) {
            double power = values[weighting] * values[weighting];
            if (!std::isfinite(power) || power < 0.0) power = 0.0;
            energy_[weighting] += power;
            peakPower_[weighting] = std::max(peakPower_[weighting], power);
            if (firstBlock) {
                blockPower[weighting] += power;
            } else {
                fastPower_[weighting] += fastAlpha_ * (power - fastPower_[weighting]);
                slowPower_[weighting] += slowAlpha_ * (power - slowPower_[weighting]);
                fastMaxPower_[weighting] = std::max(fastMaxPower_[weighting],
                                                    fastPower_[weighting]);
                fastMinPower_[weighting] = std::min(fastMinPower_[weighting],
                                                    fastPower_[weighting]);
                slowMaxPower_[weighting] = std::max(slowMaxPower_[weighting],
                                                    slowPower_[weighting]);
                slowMinPower_[weighting] = std::min(slowMinPower_[weighting],
                                                    slowPower_[weighting]);
            }
        }
        ++sampleCount_;
    }

    if (firstBlock) {
        // Initialize the time-weighted detectors to the first block's mean square. This avoids a
        // spurious ramp from zero on every stream start/reset while preserving the exact 125 ms /
        // 1 s recursive response for every following sample and for real level steps.
        for (std::uint32_t weighting = 0; weighting < kSplWeightingCount; ++weighting) {
            const double meanPower = blockPower[weighting] / static_cast<double>(frames);
            fastPower_[weighting] = meanPower;
            slowPower_[weighting] = meanPower;
            fastMaxPower_[weighting] = meanPower;
            slowMaxPower_[weighting] = meanPower;
            fastMinPower_[weighting] = meanPower;
            slowMinPower_[weighting] = meanPower;
        }
        measurementInitialized_ = true;
    }

    SplFrame& frame = publishFrame_;
    frame.sequence = ++sequence_;
    frame.sampleRate = sampleRate;
    frame.sampleCount = sampleCount_;
    frame.elapsedMillis =
        (sampleCount_ * 1000ULL) / static_cast<std::uint64_t>(sampleRate);
    frame.floorDb = kSplFloorDb;
    frame.weightingFit = weightingFit_ ? 1u : 0u;
    for (std::uint32_t weighting = 0; weighting < kSplWeightingCount; ++weighting) {
        frame.fastDb[weighting] = powerToDb(fastPower_[weighting]);
        frame.slowDb[weighting] = powerToDb(slowPower_[weighting]);
        frame.fastMaxDb[weighting] = powerToDb(fastMaxPower_[weighting]);
        frame.slowMaxDb[weighting] = powerToDb(slowMaxPower_[weighting]);
        frame.fastMinDb[weighting] = powerToDb(fastMinPower_[weighting]);
        frame.slowMinDb[weighting] = powerToDb(slowMinPower_[weighting]);
        frame.peakDb[weighting] = powerToDb(peakPower_[weighting]);
        const double meanSquare = sampleCount_ == 0
                                      ? 0.0
                                      : energy_[weighting] / static_cast<double>(sampleCount_);
        frame.leqDb[weighting] = powerToDb(meanSquare);
    }
    frameBuffer_.publish(frame);
}

bool SplAnalyzer::loadLatest(SplFrame& out) noexcept {
    return frameBuffer_.loadLatest(out);
}

}  // namespace spectra
