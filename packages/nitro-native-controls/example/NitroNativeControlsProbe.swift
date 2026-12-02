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
}
