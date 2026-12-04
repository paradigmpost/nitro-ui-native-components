internal import NitroUIRenderer
internal import UIKit

extension Corner {
  func toCACornerMask() -> CACornerMask {
    switch self {
    case .topleft:
      return .layerMinXMinYCorner
    case .topright:
      return .layerMaxXMinYCorner
    case .bottomleft:
      return .layerMinXMaxYCorner
    case .bottomright:
      return .layerMaxXMaxYCorner
    }
  }
}
