cmake_minimum_required(VERSION 3.28)
project(oneplus_ace3v_adblock LANGUAGES CXX)
add_subdirectory(
        "${CMAKE_CURRENT_LIST_DIR}/../../../../zygisk-backend"
        "${CMAKE_CURRENT_BINARY_DIR}/zygisk-backend")
