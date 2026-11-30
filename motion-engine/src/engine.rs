#[derive(Clone, Copy)]
pub struct MotionParams {
    pub progress: f32,
    pub intensity: f32,
    pub center_x: f32,
    pub center_y: f32,
}

pub struct EngineState {
    pub effect_id: i32,
    pub elapsed: f32,
    pub duration: f32,
    pub intensity: f32,
}

impl EngineState {
    pub fn new() -> Self {
        Self { effect_id: 0, elapsed: 0.0, duration: 1.25, intensity: 0.8 }
    }

    pub fn set_effect(&mut self, effect_id: i32) {
        self.effect_id = effect_id.clamp(0, 3);
        self.elapsed = 0.0;
    }

    pub fn update(&mut self, delta: f32) -> MotionParams {
        self.elapsed = (self.elapsed + delta.max(0.0)).min(self.duration);
        let t = (self.elapsed / self.duration).clamp(0.0, 1.0);
        // Smoothstep curve: no abrupt start or stop.
        let progress = t * t * (3.0 - 2.0 * t);
        MotionParams { progress, intensity: self.intensity, center_x: 0.5, center_y: 0.5 }
    }
}
