#pragma once

#include <cstdint>

namespace spectra {

/**
 * Properties of an opened input stream. Android's Oboe adapter fills this from the actual stream
 * after open; the DSP core never assumes the requested rate or channel count was granted.
 */
struct AudioFormat {
    std::uint32_t sampleRate = 0;
    std::uint32_t channelCount = 0;
    std::uint32_t framesPerBurst = 0;
    std::uint32_t inputPreset = 0;
    bool exclusive = false;
    std::int32_t deviceId = 0;
};

}  // namespace spectra
