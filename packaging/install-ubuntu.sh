#!/usr/bin/env bash
# Kept for older instructions: the universal installer handles Ubuntu too.
exec "$(dirname "${BASH_SOURCE[0]}")/install-linux.sh" "$@"
