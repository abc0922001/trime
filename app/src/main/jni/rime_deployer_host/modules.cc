// SPDX-FileCopyrightText: 2026 abc0922001
// SPDX-License-Identifier: GPL-3.0-or-later
//
// Host-only helper for rime_deployer: references every built-in librime module
// explicitly so the static library does not need /WHOLEARCHIVE (which would
// pull the Windows version resource in twice).

extern void rime_declare_module_dependencies();

namespace {
struct HostModuleLinker {
  HostModuleLinker() { rime_declare_module_dependencies(); }
} host_module_linker;
}  // namespace
