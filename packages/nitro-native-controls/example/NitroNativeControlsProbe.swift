// Real-input probe for nitro-native-controls in NitroUI's example app. scripts/run-ui-probe.sh
// runs it from react-native-nitro-ui's UI-test target, against the NitroUI app by bundle id.
import XCTest

final class NitroNativeControlsProbe: XCTestCase {
  private let app = XCUIApplication(bundleIdentifier: "com.margelo.NitroUI-Example")

  private func value(_ element: XCUIElement) -> String {
    String(describing: element.value ?? "nil")
  }

  private func label(containing text: String) -> String {
    let match = app.staticTexts.containing(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
    return match.exists ? match.label : "(no label containing \(text))"
  }

  func testSwitch() throws {
    app.activate()
    let controlled = app.switches["controlled switch"]
    XCTAssertTrue(controlled.waitForExistence(timeout: 20), "the Controls screen did not show")

    let report = { (step: String) in
      print("PROBE \(step): controlled=\(self.value(controlled)) text='\(self.label(containing: "controlled:"))'")
    }
    report("start")
    controlled.tap()
    sleep(1)
    report("after tap 1")
    controlled.tap()
    sleep(1)
    report("after tap 2")

    let rejecting = app.switches["rejecting switch"]
    print("PROBE rejecting before=\(value(rejecting))")
    rejecting.tap()
    sleep(1)
    print("PROBE rejecting after tap=\(value(rejecting))")

    let uncontrolled = app.switches["uncontrolled off"]
    print("PROBE uncontrolled before=\(value(uncontrolled))")
    uncontrolled.tap()
    sleep(1)
    print("PROBE uncontrolled after tap=\(value(uncontrolled))")

    let disabled = app.switches["disabled switch"]
    print("PROBE disabled enabled=\(disabled.isEnabled) value=\(value(disabled))")
    disabled.tap()
    sleep(1)
    print("PROBE disabled after tap=\(value(disabled))")

    for name in ["controlled switch", "uncontrolled off", "sized switch"] {
      print("PROBE frame \(name)=\(app.switches[name].frame)")
    }
    let shot = XCTAttachment(screenshot: app.screenshot())
    shot.lifetime = .keepAlways
    add(shot)
  }

  func testProgressSliderSegments() throws {
    app.activate()
    let slider = app.sliders["level slider"]
    guard slider.waitForExistence(timeout: 20) else {
      for line in app.debugDescription.split(separator: "\n") where line.contains("lider") || line.contains("segment") || line.contains("progress") || line.contains("Long") {
        print("PROBE tree: \(line)")
      }
      XCTFail("no 'level slider' slider")
      return
    }
    for _ in 0..<4 where !slider.isHittable { app.swipeUp() }
    let resizing = app.descendants(matching: .any)["resizing segments"]
    let progress = app.descendants(matching: .any)["linear progress"]
    print("PROBE start: level='\(label(containing: "level:"))' slider=\(value(slider)) progress=\(value(progress)) progressFrame=\(progress.frame)")
    slider.adjust(toNormalizedSliderPosition: 0.8)
    sleep(1)
    print("PROBE after adjust: level='\(label(containing: "level:"))' slider=\(value(slider)) progress=\(value(progress))")
    print("PROBE disabled slider enabled=\(app.sliders["disabled slider"].isEnabled) value=\(value(app.sliders["disabled slider"]))")

    print("PROBE segments before: '\(label(containing: "segment:"))' resizingFrame=\(resizing.frame)")
    app.buttons["Long labels"].firstMatch.tap()
    sleep(1)
    print("PROBE segments after: '\(label(containing: "segment:"))' resizingFrame=\(resizing.frame)")
    let segmentsTree = app.descendants(matching: .any).matching(NSPredicate(format: "label == 'segments' OR label == 'resizing segments'"))
    for index in 0..<segmentsTree.count {
      let element = segmentsTree.element(boundBy: index)
      print("PROBE tree \(index): type=\(element.elementType.rawValue) frame=\(element.frame)")
    }
  }
}
