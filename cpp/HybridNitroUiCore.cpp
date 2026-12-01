#include "HybridNitroUiCore.hpp"

#include "NitroUiSizingEngine.hpp"
#include "NitroUiSystemImages.hpp"
#include "core/NitroUiClock.hpp"
#include "core/NitroUiPerf.hpp"

#include <string>

namespace margelo::nitro::nitroui {

  double HybridNitroUiCore::now() {
    return NitroUiClock::nowMs();
  }

  void HybridNitroUiCore::setPerfEnabled(bool enabled) {
    NitroUiPerf::setEnabled(enabled);
  }

  std::vector<NitroUiPerfEvent> HybridNitroUiCore::drainPerf() {
    // These strings are the values of the JS-visible `NitroUiPerfEvent.kind`.
    static const std::string propsApplied = "propsApplied";
    static const std::string firstFrame = "firstFrame";
    static const std::string dropped = "dropped";
    static const std::string recycled = "recycled";
    static const std::string unknown = "unknown";

    std::vector<NitroUiPerfEvent> events;
    for (const auto& mark: NitroUiPerf::drain()) {
      const std::string& kind = mark.kind == NitroUiPerf::KIND_PROPS_APPLIED
        ? propsApplied
        : (mark.kind == NitroUiPerf::KIND_FIRST_FRAME
               ? firstFrame
               : (mark.kind == NitroUiPerf::KIND_DROPPED
                      ? dropped
                      : (mark.kind == NitroUiPerf::KIND_RECYCLED ? recycled
                                                                 : unknown)));
      events.emplace_back(static_cast<double>(mark.instanceId), kind,
                          static_cast<double>(mark.timeNs) / 1000000.0);
    }
    return events;
  }

  // MARK: - Sizing diagnostics

  NitroUiSizingStats HybridNitroUiCore::sizingStats() {
    const NitroUiSizingCounters engine = NitroUiSizingEngine::shared().stats();
    return NitroUiSizingStats(
        /* cachedSizes */ static_cast<double>(engine.cachedSizes),
        /* environmentEpoch */ static_cast<double>(engine.environmentEpoch),
        /* measurements */ static_cast<double>(engine.measurements),
        /* reportsQueued */ static_cast<double>(engine.reportsQueued),
        /* reportsDropped */ static_cast<double>(engine.reportsDropped),
        /* reportsConfirmed */ static_cast<double>(engine.reportsConfirmed),
        /* correctionsImmediate */ static_cast<double>(engine.correctionsImmediate),
        /* correctionsBatched */ static_cast<double>(engine.correctionsBatched),
        /* flushes */ static_cast<double>(engine.flushes),
        /* changedFlushes */ static_cast<double>(engine.changedFlushes),
        /* lastFlushMs */ static_cast<double>(engine.lastFlushNs) / 1000000.0,
        /* maxFlushMs */ static_cast<double>(engine.maxFlushNs) / 1000000.0,
        /* traceDropped */ static_cast<double>(engine.traceDropped),
        /* ledgerEntries */ static_cast<double>(engine.ledgerEntries),
        /* registryEntries */ static_cast<double>(engine.registryEntries));
  }

  double HybridNitroUiCore::nextSizingId() {
    return static_cast<double>(NitroUiSizingEngine::nextInstanceId());
  }

  void HybridNitroUiCore::seedSizingSize(const std::string& componentName, const std::string& sizingKey, double width,
                                         double height) {
    NitroUiSizingEngine::shared().seedSize(componentName.c_str(), sizingKey, static_cast<float>(width),
                                           static_cast<float>(height), 0u);
  }

  void HybridNitroUiCore::invalidateSizingEnvironment() {
    NitroUiSizingEngine::shared().invalidateEnvironment();
  }

  double HybridNitroUiCore::prewarmSizing(const std::vector<std::string>& componentNames) {
    double prewarmed = 0;
    for (const std::string& name: componentNames) {
      if (NitroUiSizingEngine::shared().prewarm(name.c_str())) {
        prewarmed += 1;
      }
    }
    return prewarmed;
  }

  void HybridNitroUiCore::setSizingTraceEnabled(bool enabled) {
    NitroUiSizingEngine::shared().setTraceEnabled(enabled);
  }

  std::vector<NitroUiSizingTraceEvent> HybridNitroUiCore::drainSizingTrace() {
    static const std::string laidOut = "laidOut";
    static const std::string corrected = "corrected";
    static const std::string drew = "drew";
    static const std::string unknown = "unknown";

    std::vector<NitroUiSizingTraceEvent> events;
    for (const auto& entry: NitroUiSizingEngine::shared().drainTrace()) {
      const std::string& stage = entry.stage == NitroUiSizingEngine::kStageLaidOut
        ? laidOut
        : (entry.stage == NitroUiSizingEngine::kStageCorrected
               ? corrected
               : (entry.stage == NitroUiSizingEngine::kStageDrew ? drew : unknown));
      events.emplace_back(static_cast<double>(entry.instanceId), stage, static_cast<double>(entry.width),
                          static_cast<double>(entry.height), static_cast<double>(entry.timeNs) / 1000000.0);
    }
    return events;
  }

  Promise<std::vector<std::string>> HybridNitroUiCore::unresolvedSystemImageNames(const std::vector<std::string>& names) {
    if (names.empty()) {
      return Promise<std::vector<std::string>>::resolved(std::vector<std::string>{});
    }
#if defined(__APPLE__)
    // UIKit resolves a symbol name on the main thread, so the answer arrives later.
    auto promise = Promise<std::vector<std::string>>::pending();
    NitroUiUnresolvedSystemImages(
        names, [promise](std::vector<std::string>&& unresolved) { promise.resolve(std::move(unresolved)); });
    return promise;
#else
    // No SF Symbols here, so nothing is unresolved and nothing is looked up.
    return Promise<std::vector<std::string>>::resolved(std::vector<std::string>{});
#endif
  }

} // namespace margelo::nitro::nitroui
