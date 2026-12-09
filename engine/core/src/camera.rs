//! host camera frames supplied to the emulated camera service.

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Frame {
    pub width: u32,
    pub height: u32,
    /// tightly packed RGB bytes, row by row.
    pub rgb: Vec<u8>,
}

pub trait Camera: Send {
    /// starts or stops capture for one of the guest's camera ports.
    fn capturing(&mut self, port: usize, on: bool);

    /// returns the newest frame available for a guest camera port.
    fn frame(&mut self, port: usize) -> Option<Frame>;
}
