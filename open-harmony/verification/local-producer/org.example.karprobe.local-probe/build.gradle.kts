import love.yinlin.adaptation.adaptation

adaptation {
    upstream(libs.findLibrary("local-probe").get())
    harmony()
}
