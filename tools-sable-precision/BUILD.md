Windows x64 local physics frame for Sable 2.0.7
Base https://github.com/wefcdse/sable-floating-origin.git 4b873afc8b94b212aa0b715c0d761013ef6a9b5b
Rapier https://github.com/wefcdse/rapier 93cab0d946e17f95ba25edd7872cd109f5d0091e
From base checkout run git apply <absolute-path-to-changes.patch>
Use nightly-2026-01-29-x86_64-pc-windows-gnu with w64devkit 1.23.0 bin on PATH. If missing, supply libgcc_eh.a from the Rust sysroot lib/rustlib/x86_64-pc-windows-gnu/lib/self-contained to the linker.
In sable_rapier/src/main/rust run in PowerShell
$env:RUSTFLAGS='-C link-arg=-Wl,--no-insert-timestamp'
cargo build --release -p sable_rapier --locked -j 6
With JDK 21, absolute paths and an original NeoForge Sable 2.0.7 jar
java -cp lz4-java-1.8.0.jar Pack.java <original.jar> <target/release/sable_rapier.dll> <output.jar>
Only the Windows x86_64 native binary is replaced. Use one Sable jar only.
