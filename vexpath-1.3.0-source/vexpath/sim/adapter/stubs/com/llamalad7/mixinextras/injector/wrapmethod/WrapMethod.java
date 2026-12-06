package com.llamalad7.mixinextras.injector.wrapmethod; public @interface WrapMethod { String[] method(); boolean remap() default true; }
