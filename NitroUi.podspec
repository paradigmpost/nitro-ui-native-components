require "json"

package = JSON.parse(File.read(File.join(__dir__, "package.json")))

# React Native CLI still discovers an iOS dependency through its podspec.
# Native sources and dependencies are built through Package.swift.
Pod::Spec.new do |s|
  s.name         = "NitroUi"
  s.version      = package["version"]
  s.summary      = package["description"]
  s.homepage     = package["homepage"]
  s.license      = package["license"]
  s.authors      = package["author"]
  s.source       = { :git => "https://github.com/dannyhw/react-native-nitro-ui.git", :tag => "v#{s.version}" }
  s.ios.deployment_target = "16.0"
end
