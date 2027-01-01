#![cfg_attr(not(test), no_std)]
include!("../build/guest.rs");

#[no_mangle]
pub extern "system" fn Java_org_thorrecomp_dev_MainActivity_smoke(
    _env: *mut core::ffi::c_void, _class: *mut core::ffi::c_void
) -> i32 {
    guest() as i32
}

#[cfg(not(test))]
#[panic_handler]
fn panic(_: &core::panic::PanicInfo) -> ! {
    loop { core::hint::spin_loop() }
}

#[test]
fn reference() {
    assert_eq!(Java_org_thorrecomp_dev_MainActivity_smoke(core::ptr::null_mut(), core::ptr::null_mut()), 42);
}
