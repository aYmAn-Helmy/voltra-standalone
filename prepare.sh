#!/bin/bash
set -eu
mkdir -p assets
fetch() {
  local url="$1" name="assets/$2" digest="$3"
  if [ ! -f "$name" ]; then curl -fsSL "$url" -o "$name"; fi
  echo "$digest  $name" | sha256sum -c -
}
fetch "https://raw.githubusercontent.com/af950833/mttl_w01_standalone/main/firmware/comMTTL-W01_2.1.2.fwr" comMTTL-W01_2.1.2.fwr 402fa8307a42207707d75185e672f4314a740bb1a8be4abb44483f6bce60d9cd
fetch "https://raw.githubusercontent.com/af950833/mttl_w01/main/work/firmware/1.0.66/comMTTL-W01_1.0.66.fwr" comMTTL-W01_1.0.66.fwr d780b578af69d52f3a05191a8e7d91a20e05085a912722327481cd5663682c04
fetch "https://raw.githubusercontent.com/af950833/mttl_w01_standalone/v2.1.1/firmware/comMTTL-W01_2.1.1.fwr" comMTTL-W01_2.1.1.fwr 362f92df30f16fadcfd012ba20557ce58466f08706e99bca6cf6e1f67ae1ce9f
