internal import NitroUIRenderer
internal import UIKit

extension CornerCurve {
  init(_ uiCornerCurve: CALayerCornerCurve) {
    switch uiCornerCurve {
    case .circular:
      self = .circular
    case .continuous:
      self = .continuous
    default:
      preconditionFailure("Unknown corner curve: \(uiCornerCurve.rawValue)")
    }
  }

  func toUICornerCurve() -> CALayerCornerCurve {
    switch self {
    case .circular:
      return .circular
    case .continuous:
      return .continuous
    }
  }
}
