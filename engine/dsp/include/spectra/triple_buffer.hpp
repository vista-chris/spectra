#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <type_traits>
#include <utility>

namespace spectra {

/**
 * Allocation-free, lock-free single-writer / single-reader triple buffer for the newest value.
 *
 * The writer may overwrite an unconsumed value; the reader always receives a complete snapshot,
 * never a torn one. The writer and reader each own one slot and atomically exchange the third.
 * No operation blocks on the other thread and no heap memory is touched after construction.
 */
template <typename T>
class TripleBuffer {
public:
    TripleBuffer() = default;
    explicit TripleBuffer(const T& initial)
        : buffers_{initial, initial, initial}, last_(initial) {}

    TripleBuffer(const TripleBuffer&) = delete;
    TripleBuffer& operator=(const TripleBuffer&) = delete;

    /** Publish a new value. Must only be called by the single writer thread. */
    void publish(const T& value) noexcept(std::is_nothrow_copy_assignable_v<T>) {
        buffers_[front_] = value;
        const std::uint32_t previous =
            flags_.exchange(front_ | kDirty, std::memory_order_acq_rel);
        front_ = previous & kIndexMask;
    }

    /**
     * Consume the newest unpublished value, if one exists.
     * Must only be called by the single reader thread.
     */
    bool consume(T& out) noexcept(std::is_nothrow_copy_assignable_v<T>) {
        const std::uint32_t previous =
            flags_.exchange(back_, std::memory_order_acq_rel);
        back_ = previous & kIndexMask;
        if ((previous & kDirty) == 0) {
            return false;
        }
        out = buffers_[back_];
        last_ = out;
        return true;
    }

    /**
     * Copy the newest value into `out`; when nothing new was published, return the previous one.
     * Reader-owned; no allocation and no waiting.
     */
    bool loadLatest(T& out) noexcept(std::is_nothrow_copy_assignable_v<T>) {
        T latest{};
        if (consume(latest)) {
            last_ = latest;
            out = latest;
            return true;
        }
        out = last_;
        return false;
    }

private:
    static constexpr std::uint32_t kDirty = 0b100;
    static constexpr std::uint32_t kIndexMask = 0b011;

    std::array<T, 3> buffers_{};
    T last_{};
    // Bits 0..1 select the shared slot; bit 2 marks it as containing unconsumed data.
    std::atomic<std::uint32_t> flags_{2};
    std::uint32_t front_ = 0;
    std::uint32_t back_ = 1;
};

}  // namespace spectra
