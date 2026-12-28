# Flutter / React Native pass (Dec 28): first screen, a scroll down and back, a tap in the middle; fps.swift measures the
# frame rate from the recording and the runtime's perf probe reports stalls and tap response
wait 12
shot 0-start
swipe 50% 75% 50% 30%
wait 2
swipe 50% 30% 50% 75%
wait 2
shot 1-after-scroll
tap 50% 50%
wait 4
shot 2-after-tap
