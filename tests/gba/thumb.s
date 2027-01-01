/* Original ARM to Thumb diagnostic. Writes a green pixel and loops in Thumb. */
.syntax unified
.cpu arm7tdmi
.arm
.section .text,"ax"
.global _start
_start:
    ldr r0, =thumb_code
    bx r0
.thumb
.thumb_func
thumb_code:
    ldr r0, =0x04000000
    ldr r1, =0x0403
    strh r1, [r0]
    ldr r0, =0x06000000
    ldr r1, =0x03e0
    strh r1, [r0]
1:  b 1b
.align 2
.ltorg
