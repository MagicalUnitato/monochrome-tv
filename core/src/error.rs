use crate::messages::CoreMessage;
#[derive(Debug, Clone, thiserror::Error, uniffi::Error)]
#[uniffi(flat_error)]
pub enum CoreError {
    #[error("{message}")]
    Api { code: u16, message: String },
    #[error("{0}")]
    Network(String),
    #[error("Playback check required")]
    SessionRequired,
    #[error("{0}")]
    Malformed(String),
    #[error("{0}")]
    Internal(String),
}

impl CoreError {
    pub fn api(code: u16, message: impl Into<String>) -> Self {
        CoreError::Api { code, message: message.into() }
    }

    pub fn msg(message: impl Into<String>) -> Self {
        CoreError::Network(message.into())
    }
}

impl From<reqwest::Error> for CoreError {
    fn from(e: reqwest::Error) -> Self {
        if e.is_decode() {
            CoreError::Malformed(CoreMessage::MalformedResponse.into())
        } else if e.is_timeout() {
            CoreError::Network(CoreMessage::RequestTimedOut.into())
        } else {
            CoreError::Network(CoreMessage::ConnectionFailed.into())
        }
    }
}

impl From<serde_json::Error> for CoreError {
    fn from(_: serde_json::Error) -> Self {
        CoreError::Malformed(CoreMessage::MalformedResponse.into())
    }
}

pub type Result<T, E = CoreError> = std::result::Result<T, E>;
