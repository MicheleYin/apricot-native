//! host microphone samples supplied to the emulated microphone service.

pub trait Microphone: Send {
    /// starts or stops host capture while a title samples.
    fn sampling(&mut self, on: bool);

    /// fills `out` with mono samples in -1.0..=1.0 at `rate` samples per second.
    fn read(&mut self, rate: f64, out: &mut [f32]);
}
